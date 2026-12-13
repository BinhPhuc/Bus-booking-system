package com.example.busbooking.notification;

import com.example.busbooking.exception.EmailDeliveryException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import java.time.Instant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class SmtpEmailVerificationSenderTest {
    @Test
    void composesEmailWithOtpAndExpiry() {
        JavaMailSender javaMailSender = mock(JavaMailSender.class);
        var smtpEmailVerificationSender = new SmtpEmailVerificationSender(javaMailSender, "noreply@example.com");
        smtpEmailVerificationSender.send("hoang@example.com", "012345", Instant.parse("2026-10-22T00:10:00Z"));
        var message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(javaMailSender).send(message.capture());
        assertThat(message.getValue().getTo()).containsExactly("hoang@example.com");
        assertThat(message.getValue().getFrom()).isEqualTo("noreply@example.com");
        assertThat(message.getValue().getText()).contains("012345", "2026-10-22T00:10:00Z");
    }

    @Test
    void doesNotExposeSmtpDetailsOnFailure() {
        JavaMailSender javaMailSender = mock(JavaMailSender.class);
        doThrow(new MailSendException("sensitive SMTP details"))
                .when(javaMailSender).send(any(SimpleMailMessage.class));
        var smtpEmailVerificationSender = new SmtpEmailVerificationSender(javaMailSender, "noreply@example.com");
        assertThatThrownBy(() -> smtpEmailVerificationSender.send("hoang@example.com", "012345", Instant.now()))
                .isInstanceOf(EmailDeliveryException.class)
                .hasMessageNotContaining("sensitive")
                .hasMessageNotContaining("012345")
                .hasNoCause();
    }
}
