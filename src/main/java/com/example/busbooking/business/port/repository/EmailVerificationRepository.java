package com.example.busbooking.business.port.repository;

import com.example.busbooking.domain.model.User;
import java.time.Duration;
import java.time.Clock;
import java.time.Instant;

public interface EmailVerificationRepository {
    // Account, challenge (without a code yet) and the outbox request commit together.
    User createPending(User user, Instant now, Instant expiresAt);
    // Read the clock after acquiring the account lock, not before waiting for it.
    boolean verify(String email, String digest, Clock clock, int maxAttempts);
    // Invalidates the current code and queues a new delivery.
    ResendResult replace(String email, Instant now, Instant expiresAt, Duration cooldown);

    enum ResendResult { REPLACED, IGNORED, TOO_SOON }
}
