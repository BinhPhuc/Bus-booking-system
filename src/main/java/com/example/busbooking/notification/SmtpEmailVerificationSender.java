package com.example.busbooking.notification;

import com.example.busbooking.exception.EmailDeliveryException;
import lombok.RequiredArgsConstructor;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import java.time.Instant;

@RequiredArgsConstructor
public final class SmtpEmailVerificationSender {
    private final JavaMailSender javaMailSender;
    private final String from;

    public void send(String email, String code, Instant expiresAt) {
        SimpleMailMessage simpleMailMessage = new SimpleMailMessage();
        simpleMailMessage.setFrom(from);
        simpleMailMessage.setTo(email);
        simpleMailMessage.setSubject("Xác minh email — Bus Booking");
        simpleMailMessage.setText("Mã xác minh email của bạn: " + code
                + "\nMã có hiệu lực trong 10 phút, đến " + expiresAt
                + " (UTC).\nKhông chia sẻ mã này với người khác."
                + "\nNếu bạn không đăng ký, hãy bỏ qua email này.");
        try { javaMailSender.send(simpleMailMessage); }
        catch (MailException failure) {
            // Do not propagate SMTP details that may contain addresses, credentials or message body.
            throw new EmailDeliveryException();
        }
    }
}
