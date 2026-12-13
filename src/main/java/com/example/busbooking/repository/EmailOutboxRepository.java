package com.example.busbooking.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.function.IntFunction;
import java.util.function.UnaryOperator;

@Repository
@RequiredArgsConstructor
public class EmailOutboxRepository {
    private final JdbcTemplate jdbcTemplate;

    public void enqueue(long userId, Instant now) {
        jdbcTemplate.update("""
                INSERT INTO email_outbox(user_id, attempts, next_attempt_at, created_at)
                VALUES (?, 0, ?, ?)
                ON CONFLICT (user_id) DO UPDATE
                SET attempts = 0, next_attempt_at = EXCLUDED.next_attempt_at
                """, userId, Timestamp.from(now), Timestamp.from(now));
    }

    @Transactional
    public Optional<Claim> claimNext(Instant now, int maxAttempts, IntFunction<Duration> retryDelay) {
        // SKIP LOCKED: two instances polling at once never take the same request.
        var due = jdbcTemplate.query("""
                SELECT user_id, attempts FROM email_outbox
                WHERE next_attempt_at <= ? AND attempts < ?
                ORDER BY next_attempt_at
                LIMIT 1
                FOR UPDATE SKIP LOCKED
                """, (row, index) -> new Claim(row.getLong("user_id"), row.getInt("attempts") + 1),
                Timestamp.from(now), maxAttempts);
        if (due.isEmpty()) { return Optional.empty(); }
        Claim claim = due.getFirst();
        jdbcTemplate.update("UPDATE email_outbox SET attempts = ?, next_attempt_at = ? WHERE user_id = ?",
                claim.attempt(), Timestamp.from(now.plus(retryDelay.apply(claim.attempt()))), claim.userId());
        return Optional.of(claim);
    }

    @Transactional
    public Optional<String> issueCode(long userId, UnaryOperator<String> digestForEmail, Instant expiresAt) {
        var accounts = jdbcTemplate.query("SELECT email, email_verified, status FROM users WHERE id = ? FOR UPDATE",
                (row, index) -> new Account(row.getString("email"), row.getBoolean("email_verified"),
                        "ACTIVE".equals(row.getString("status"))), userId);
        if (accounts.isEmpty()) { return Optional.empty(); }
        Account account = accounts.getFirst();
        if (account.verified() || !account.active()) { return Optional.empty(); }
        int issued = jdbcTemplate.update("""
                UPDATE email_verifications SET code_hash = ?, expires_at = ?, failed_attempts = 0
                WHERE user_id = ?
                """, digestForEmail.apply(account.email()), Timestamp.from(expiresAt), userId);
        return issued == 1 ? Optional.of(account.email()) : Optional.empty();
    }

    public void complete(Claim claim) {
        // A resend resets attempts to 0; that newer request must stay queued.
        jdbcTemplate.update("DELETE FROM email_outbox WHERE user_id = ? AND attempts = ?",
                claim.userId(), claim.attempt());
    }

    public int discardExhausted(Instant now, int maxAttempts) {
        return jdbcTemplate.update("DELETE FROM email_outbox WHERE attempts >= ? AND next_attempt_at <= ?",
                maxAttempts, Timestamp.from(now));
    }

    public record Claim(long userId, int attempt) {}
    private record Account(String email, boolean verified, boolean active) { }
}
