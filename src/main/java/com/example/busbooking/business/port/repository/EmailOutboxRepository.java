package com.example.busbooking.business.port.repository;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.function.IntFunction;
import java.util.function.UnaryOperator;

/** Queue of pending verification mails, shared by every backend instance. */
public interface EmailOutboxRepository {
    /**
     * Takes the next due request and schedules its retry in the same step, so another instance
     * skips it and a crash before {@link #complete} leaves it queued. retryDelay receives the
     * attempt number being started (1 for the first).
     */
    Optional<Claim> claimNext(Instant now, int maxAttempts, IntFunction<Duration> retryDelay);

    /** Stores the digest of a new code and returns the address to mail, or empty if no mail is owed. */
    Optional<String> issueCode(long userId, UnaryOperator<String> digestForEmail, Instant expiresAt);

    /** Removes the request unless it was queued again since it was claimed. */
    void complete(Claim claim);

    /** Drops requests that used every attempt; returns how many. */
    int discardExhausted(Instant now, int maxAttempts);

    record Claim(long userId, int attempt) { }
}
