package com.example.busbooking.service;

import com.example.busbooking.business.port.repository.EmailVerificationRepository;
import com.example.busbooking.business.port.security.VerificationCodeProvider;
import com.example.busbooking.domain.model.User;
import com.example.busbooking.dto.auth.request.VerifyEmailRequest;
import com.example.busbooking.exception.InvalidVerificationCodeException;
import com.example.busbooking.exception.VerificationRateLimitException;
import org.springframework.stereotype.Service;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Service
public class EmailVerificationService {
    public static final Duration CODE_TTL = Duration.ofMinutes(10);
    public static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);
    public static final int MAX_ATTEMPTS = 5;

    private final EmailVerificationRepository repository;
    private final VerificationCodeProvider codes;
    private final Clock clock;

    public EmailVerificationService(EmailVerificationRepository repository, VerificationCodeProvider codes,
                                    Clock clock) {
        this.repository = repository;
        this.codes = codes;
        this.clock = clock;
    }

    public User register(User pendingUser) {
        Instant now = clock.instant();
        // The mail is only queued here; EmailOutboxDispatcher issues the code and sends it.
        return repository.createPending(pendingUser, now, now.plus(CODE_TTL));
    }

    public void verify(VerifyEmailRequest request) {
        if (request == null || request.code() == null || !request.code().matches("[0-9]{6}")) {
            throw new InvalidVerificationCodeException();
        }
        String email = AuthInputPolicy.email(request.email());
        // Repository returns an outcome so incorrect-attempt increments commit before throwing.
        if (!repository.verify(email, codes.digest(email, request.code()), clock, MAX_ATTEMPTS)) {
            throw new InvalidVerificationCodeException();
        }
    }

    public void resend(String rawEmail) {
        String email = AuthInputPolicy.email(rawEmail);
        Instant now = clock.instant();
        var result = repository.replace(email, now, now.plus(CODE_TTL), RESEND_COOLDOWN);
        if (result == EmailVerificationRepository.ResendResult.TOO_SOON) {
            throw new VerificationRateLimitException();
        }
        // Unknown/verified/inactive accounts receive the same successful outward response.
    }
}
