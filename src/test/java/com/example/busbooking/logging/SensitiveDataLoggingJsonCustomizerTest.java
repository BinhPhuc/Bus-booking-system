package com.example.busbooking.logging;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;
import org.junit.jupiter.api.Test;
import org.springframework.boot.json.JsonWriter;

import static org.assertj.core.api.Assertions.assertThat;

class SensitiveDataLoggingJsonCustomizerTest {
    @Test
    void masksSensitiveStructuredFieldNames() {
        for (String field : new String[] {"password", "mdc.accessToken", "request.verification_code", "otp"}) {
            assertThat(SensitiveDataLoggingJsonCustomizer.isSensitiveField(field)).isTrue();
        }
        assertThat(SensitiveDataLoggingJsonCustomizer.isSensitiveField("bookingCode")).isFalse();
    }

    @Test
    void masksCredentialAssignmentsWithoutChangingOrdinaryLogText() {
        String message = "login password=super-secret authorization=Bearer abc.def otp: '123456'";

        String sanitized = SensitiveDataLoggingJsonCustomizer.redactAssignments(message);

        assertThat(sanitized)
                .contains("password=[REDACTED]")
                .contains("authorization=[REDACTED]")
                .contains("otp: [REDACTED]")
                .doesNotContain("super-secret", "abc.def", "123456");
        assertThat(SensitiveDataLoggingJsonCustomizer.redactAssignments("request completed status=200"))
                .isEqualTo("request completed status=200");
    }

    @Test
    void appliesRedactionToJsonLogFieldsAndMessages() {
        Logger logger = new LoggerContext().getLogger("test");
        ILoggingEvent event = new LoggingEvent("test", logger, Level.INFO,
                "login token=private-token", null, null);
        JsonWriter<ILoggingEvent> writer = JsonWriter.of(members -> {
            members.add("message", ILoggingEvent::getFormattedMessage);
            members.add("password", ignored -> "private-password");
            new SensitiveDataLoggingJsonCustomizer().customize(members);
        });

        String json = writer.writeToString(event);

        assertThat(json).contains("token=[REDACTED]", "\"password\":\"[REDACTED]\"")
                .doesNotContain("private-token", "private-password");
    }
}
