package com.example.busbooking.service;

import com.example.busbooking.dto.auth.request.VerifyEmailRequest;
import com.example.busbooking.entity.UserEntity;
import com.example.busbooking.exception.DuplicateEmailException;
import com.example.busbooking.exception.InvalidVerificationCodeException;
import com.example.busbooking.exception.SuperAdminAlreadyExistsException;
import com.example.busbooking.exception.VerificationRateLimitException;
import com.example.busbooking.repository.EmailOutboxRepository;
import com.example.busbooking.repository.EmailVerificationRepository;
import com.example.busbooking.repository.UserRepository;
import com.example.busbooking.security.HmacVerificationCodeProvider;
import com.example.busbooking.util.DatabaseConstraints;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class EmailVerificationService {
    public static final Duration CODE_TTL = Duration.ofMinutes(10);
    public static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);
    public static final int MAX_ATTEMPTS = 5;

    private final UserRepository userRepository;
    private final EmailVerificationRepository emailVerificationRepository;
    private final EmailOutboxRepository emailOutboxRepository;
    private final HmacVerificationCodeProvider hmacVerificationCodeProvider;
    private final Clock clock;

    @Transactional
    public UserEntity register(UserEntity pending) {
        if (pending.getId() != null || pending.isEmailVerified()) {
            throw new IllegalArgumentException("A new unverified user is required");
        }
        UserEntity saved;
        try {
            saved = userRepository.saveAndFlush(pending);
        } catch (DataIntegrityViolationException error) {
            if (DatabaseConstraints.isUniqueViolation(error, "uk_users_email")) {
                throw new DuplicateEmailException();
            }
            if (DatabaseConstraints.isUniqueViolation(error, "uk_users_single_super_admin")) {
                throw new SuperAdminAlreadyExistsException();
            }
            throw error;
        }
        queueVerification(saved.getId(), clock.instant());
        return saved;
    }

    // A rejected code must still commit the failed-attempt counter.
    @Transactional(noRollbackFor = InvalidVerificationCodeException.class)
    public void verify(VerifyEmailRequest verifyEmailRequest) {
        if (verifyEmailRequest == null || verifyEmailRequest.code() == null
                || !verifyEmailRequest.code().matches("[0-9]{6}")) {
            throw new InvalidVerificationCodeException();
        }
        String email = AuthInputPolicy.email(verifyEmailRequest.email());
        long userId = emailVerificationRepository.lockPendingUser(email)
                .orElseThrow(InvalidVerificationCodeException::new);
        var challenge = emailVerificationRepository.findChallenge(userId)
                .orElseThrow(InvalidVerificationCodeException::new);
        if (challenge.digest() == null || !clock.instant().isBefore(challenge.expiresAt())
                || challenge.attempts() >= MAX_ATTEMPTS) {
            throw new InvalidVerificationCodeException();
        }
        if (!hmacVerificationCodeProvider.matches(email, verifyEmailRequest.code(), challenge.digest())) {
            emailVerificationRepository.recordFailedAttempt(userId);
            throw new InvalidVerificationCodeException();
        }
        emailVerificationRepository.markVerified(userId);
    }

    @Transactional
    public void resend(String rawEmail) {
        String email = AuthInputPolicy.email(rawEmail);
        var pending = emailVerificationRepository.lockPendingUser(email);
        if (pending.isEmpty()) return;
        long userId = pending.get();
        Instant now = clock.instant();
        var challenge = emailVerificationRepository.findChallenge(userId);
        if (challenge.isPresent() && now.isBefore(challenge.get().sentAt().plus(RESEND_COOLDOWN))) {
            throw new VerificationRateLimitException();
        }
        queueVerification(userId, now);
    }

    private void queueVerification(long userId, Instant now) {
        // Invalidate the previous code immediately. The worker generates the next one before sending.
        emailVerificationRepository.resetChallenge(userId, now, now.plus(CODE_TTL));
        emailOutboxRepository.enqueue(userId, now);
    }
}
