package com.example.busbooking.data.adapter;

import com.example.busbooking.business.port.repository.EmailOutboxRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.function.IntFunction;
import java.util.function.UnaryOperator;

@Component
public class EmailOutboxRepositoryAdapter implements EmailOutboxRepository {
    private final JdbcTemplate jdbc;

    public EmailOutboxRepositoryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public Optional<Claim> claimNext(Instant now, int maxAttempts, IntFunction<Duration> retryDelay) {
        // SKIP LOCKED: two instances polling at once never take the same request.
        var due = jdbc.query("""
                SELECT user_id, attempts FROM email_outbox
                WHERE next_attempt_at <= ? AND attempts < ?
                ORDER BY next_attempt_at
                LIMIT 1
                FOR UPDATE SKIP LOCKED
                """, (row, index) -> new Claim(row.getLong("user_id"), row.getInt("attempts") + 1),
                Timestamp.from(now), maxAttempts);
        if (due.isEmpty()) { return Optional.empty(); }
        Claim claim = due.getFirst();
        jdbc.update("UPDATE email_outbox SET attempts = ?, next_attempt_at = ? WHERE user_id = ?",
                claim.attempt(), Timestamp.from(now.plus(retryDelay.apply(claim.attempt()))), claim.userId());
        return Optional.of(claim);
    }

    @Override
    @Transactional
    public Optional<String> issueCode(long userId, UnaryOperator<String> digestForEmail, Instant expiresAt) {
        var accounts = jdbc.query("SELECT email, email_verified, status FROM users WHERE id = ? FOR UPDATE",
                (row, index) -> new Account(row.getString("email"), row.getBoolean("email_verified"),
                        "ACTIVE".equals(row.getString("status"))), userId);
        if (accounts.isEmpty()) { return Optional.empty(); }
        Account account = accounts.getFirst();
        if (account.verified() || !account.active()) { return Optional.empty(); }
        int issued = jdbc.update("""
                UPDATE email_verifications SET code_hash = ?, expires_at = ?, failed_attempts = 0
                WHERE user_id = ?
                """, digestForEmail.apply(account.email()), Timestamp.from(expiresAt), userId);
        return issued == 1 ? Optional.of(account.email()) : Optional.empty();
    }

    @Override
    public void complete(Claim claim) {
        // A resend resets attempts to 0; that newer request must stay queued.
        jdbc.update("DELETE FROM email_outbox WHERE user_id = ? AND attempts = ?", claim.userId(), claim.attempt());
    }

    @Override
    public int discardExhausted(Instant now, int maxAttempts) {
        return jdbc.update("DELETE FROM email_outbox WHERE attempts >= ? AND next_attempt_at <= ?",
                maxAttempts, Timestamp.from(now));
    }

    private record Account(String email, boolean verified, boolean active) { }
}
