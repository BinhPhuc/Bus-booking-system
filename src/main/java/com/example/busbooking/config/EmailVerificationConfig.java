package com.example.busbooking.config;

import com.example.busbooking.notification.EmailOutboxWorker;
import com.example.busbooking.notification.SmtpEmailVerificationSender;
import com.example.busbooking.repository.EmailOutboxRepository;
import com.example.busbooking.security.HmacVerificationCodeProvider;
import com.example.busbooking.service.EmailOutboxDispatcher;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.EnableScheduling;
import java.time.Clock;
import java.time.Duration;

@Configuration
public class EmailVerificationConfig {
    @Bean
    public HmacVerificationCodeProvider verificationCodeProvider(@Value("${auth.email-otp-secret}") String secret) {
        return new HmacVerificationCodeProvider(secret);
    }

    @Bean
    public SmtpEmailVerificationSender emailVerificationSender(JavaMailSender javaMailSender,
                                                               @Value("${auth.mail-from}") String from) {
        return new SmtpEmailVerificationSender(javaMailSender, from);
    }

    @Bean
    public EmailOutboxDispatcher emailOutboxDispatcher(
            EmailOutboxRepository emailOutboxRepository,
            HmacVerificationCodeProvider hmacVerificationCodeProvider,
            SmtpEmailVerificationSender smtpEmailVerificationSender, Clock clock,
            @Value("${email.outbox.batch-size}") int batchSize,
            @Value("${email.outbox.max-attempts}") int maxAttempts,
            @Value("${email.outbox.retry-base-delay}") Duration retryBaseDelay) {
        return new EmailOutboxDispatcher(emailOutboxRepository, hmacVerificationCodeProvider,
                smtpEmailVerificationSender, clock, batchSize, maxAttempts, retryBaseDelay);
    }

    // Tests switch the worker off and call the dispatcher themselves.
    @Configuration
    @EnableScheduling
    @ConditionalOnProperty(name = "email.outbox.worker-enabled", havingValue = "true", matchIfMissing = true)
    static class WorkerConfig {
        @Bean
        EmailOutboxWorker emailOutboxWorker(EmailOutboxDispatcher emailOutboxDispatcher, MeterRegistry meterRegistry) {
            return new EmailOutboxWorker(emailOutboxDispatcher, meterRegistry);
        }
    }
}
