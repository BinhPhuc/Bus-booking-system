package com.example.busbooking.config;

import com.example.busbooking.business.port.notification.EmailVerificationSender;
import com.example.busbooking.business.port.repository.EmailOutboxRepository;
import com.example.busbooking.business.port.repository.EmailVerificationRepository;
import com.example.busbooking.business.port.security.VerificationCodeProvider;
import com.example.busbooking.business.service.EmailOutboxDispatcher;
import com.example.busbooking.business.service.EmailVerificationService;
import com.example.busbooking.notification.EmailOutboxWorker;
import com.example.busbooking.notification.SmtpEmailVerificationSender;
import com.example.busbooking.security.HmacVerificationCodeProvider;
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
    public VerificationCodeProvider verificationCodeProvider(@Value("${auth.email-otp-secret}") String secret) {
        return new HmacVerificationCodeProvider(secret);
    }

    @Bean
    public EmailVerificationSender emailVerificationSender(JavaMailSender sender,
                                                           @Value("${auth.mail-from}") String from) {
        return new SmtpEmailVerificationSender(sender, from);
    }

    @Bean
    public EmailVerificationService emailVerificationService(EmailVerificationRepository repository,
            VerificationCodeProvider codes, Clock clock) {
        return new EmailVerificationService(repository, codes, clock);
    }

    @Bean
    public EmailOutboxDispatcher emailOutboxDispatcher(EmailOutboxRepository outbox, VerificationCodeProvider codes,
            EmailVerificationSender sender, Clock clock,
            @Value("${email.outbox.batch-size}") int batchSize,
            @Value("${email.outbox.max-attempts}") int maxAttempts,
            @Value("${email.outbox.retry-base-delay}") Duration retryBaseDelay) {
        return new EmailOutboxDispatcher(outbox, codes, sender, clock, batchSize, maxAttempts, retryBaseDelay);
    }

    // Tests switch the worker off and call the dispatcher themselves.
    @Configuration
    @EnableScheduling
    @ConditionalOnProperty(name = "email.outbox.worker-enabled", havingValue = "true", matchIfMissing = true)
    static class WorkerConfig {
        @Bean
        EmailOutboxWorker emailOutboxWorker(EmailOutboxDispatcher dispatcher, MeterRegistry meterRegistry) {
            return new EmailOutboxWorker(dispatcher, meterRegistry);
        }
    }
}
