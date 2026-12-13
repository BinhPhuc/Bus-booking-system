package com.example.busbooking.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class EmailVerificationRepository {
    private final JdbcTemplate jdbcTemplate;

    // Read the challenge in a separate statement after the account lock is acquired.
    // A joined query could retain an old challenge while waiting for the lock.
    public Optional<Long> lockPendingUser(String email) {
        return jdbcTemplate.queryForList("""
                SELECT id FROM users
                WHERE email = ? AND status = 'ACTIVE' AND email_verified = FALSE
                FOR UPDATE
                """, Long.class, email).stream().findFirst();
    }

    public Optional<Challenge> findChallenge(long userId) {
        return jdbcTemplate.query("""
                SELECT code_hash, sent_at, expires_at, failed_attempts
                FROM email_verifications WHERE user_id = ?
                """, (row, index) -> new Challenge(row.getString("code_hash"),
                row.getTimestamp("sent_at").toInstant(), row.getTimestamp("expires_at").toInstant(),
                row.getInt("failed_attempts")), userId).stream().findFirst();
    }

    public void resetChallenge(long userId, Instant now, Instant expiresAt) {
        jdbcTemplate.update("""
                INSERT INTO email_verifications(user_id, sent_at, expires_at)
                VALUES (?, ?, ?)
                ON CONFLICT (user_id) DO UPDATE
                SET code_hash = NULL, sent_at = EXCLUDED.sent_at,
                    expires_at = EXCLUDED.expires_at, failed_attempts = 0
                """, userId, Timestamp.from(now), Timestamp.from(expiresAt));
    }

    public void recordFailedAttempt(long userId) {
        jdbcTemplate.update("UPDATE email_verifications SET failed_attempts = failed_attempts + 1 WHERE user_id = ?",
                userId);
    }

    public void markVerified(long userId) {
        jdbcTemplate.update("UPDATE users SET email_verified = TRUE WHERE id = ?", userId);
        jdbcTemplate.update("DELETE FROM email_verifications WHERE user_id = ?", userId);
    }

    public record Challenge(String digest, Instant sentAt, Instant expiresAt, int attempts) {
        @Override public String toString() { return "Challenge[REDACTED]"; }
    }
}
