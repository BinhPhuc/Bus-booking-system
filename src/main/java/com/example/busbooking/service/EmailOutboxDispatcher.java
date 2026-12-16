package com.example.busbooking.service;

import com.example.busbooking.notification.SmtpEmailVerificationSender;
import com.example.busbooking.repository.EmailOutboxRepository;
import com.example.busbooking.security.HmacVerificationCodeProvider;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Sends queued verification mails. Each run sends at most batchSize mails, which paces the SMTP
 * server; a failed mail is retried later with a growing delay, up to maxAttempts.
 */
public class EmailOutboxDispatcher {
    private static final Duration MAX_RETRY_DELAY = Duration.ofMinutes(10);

    private final EmailOutboxRepository emailOutboxRepository;
    private final HmacVerificationCodeProvider hmacVerificationCodeProvider;
    private final SmtpEmailVerificationSender smtpEmailVerificationSender;
    private final Clock clock;
    private final int batchSize;
    private final int maxAttempts;
    private final Duration retryBaseDelay;

    public EmailOutboxDispatcher(EmailOutboxRepository emailOutboxRepository,
                                 HmacVerificationCodeProvider hmacVerificationCodeProvider,
                                 SmtpEmailVerificationSender smtpEmailVerificationSender, Clock clock,
                                 int batchSize, int maxAttempts, Duration retryBaseDelay) {
        if (batchSize < 1 || maxAttempts < 1 || retryBaseDelay.isNegative() || retryBaseDelay.isZero()) {
            throw new IllegalArgumentException("Email outbox settings must be positive");
        }
        this.emailOutboxRepository = emailOutboxRepository;
        this.hmacVerificationCodeProvider = hmacVerificationCodeProvider;
        this.smtpEmailVerificationSender = smtpEmailVerificationSender;
        this.clock = clock;
        this.batchSize = batchSize;
        this.maxAttempts = maxAttempts;
        this.retryBaseDelay = retryBaseDelay;
    }

    public Result dispatchDue() {
        int abandoned = emailOutboxRepository.discardExhausted(clock.instant(), maxAttempts);
        int sent = 0;
        while (sent < batchSize) {
            Optional<EmailOutboxRepository.Claim> next = emailOutboxRepository.claimNext(
                    clock.instant(), maxAttempts, this::retryDelay);
            if (next.isEmpty()) { break; }
            EmailOutboxRepository.Claim claim = next.get();
            // The code exists only in memory here: the database gets its digest, the mail gets the code.
            String code = hmacVerificationCodeProvider.generate();
            Instant expiresAt = clock.instant().plus(EmailVerificationService.CODE_TTL);
            Optional<String> email = emailOutboxRepository.issueCode(claim.userId(),
                    address -> hmacVerificationCodeProvider.digest(address, code), expiresAt);
            if (email.isEmpty()) {
                // Account verified, deactivated or removed since the request was queued.
                emailOutboxRepository.complete(claim);
                continue;
            }
            try {
                smtpEmailVerificationSender.send(email.get(), code, expiresAt);
            } catch (RuntimeException failure) {
                // Mail server unavailable: stop this run. The request stays queued for its retry time.
                return new Result(sent, 1, abandoned);
            }
            emailOutboxRepository.complete(claim);
            sent++;
        }
        return new Result(sent, 0, abandoned);
    }

    // 1st retry after the base delay, then doubling: 30 s, 1 min, 2 min, 4 min with the defaults.
    private Duration retryDelay(int attempt) {
        Duration delay = retryBaseDelay.multipliedBy(1L << Math.min(attempt - 1, 20));
        return delay.compareTo(MAX_RETRY_DELAY) > 0 ? MAX_RETRY_DELAY : delay;
    }

    public record Result(int sent, int failed, int abandoned) { }
}
