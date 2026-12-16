package com.example.busbooking.logging;

import ch.qos.logback.classic.spi.ILoggingEvent;
import org.springframework.boot.json.JsonWriter;
import org.springframework.boot.logging.structured.StructuredLoggingJsonMembersCustomizer;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Redacts common credential fields and secret assignments before structured logs are serialized. */
public final class SensitiveDataLoggingJsonCustomizer
        implements StructuredLoggingJsonMembersCustomizer<ILoggingEvent> {
    private static final String REDACTED = "[REDACTED]";
    private static final Set<String> SENSITIVE_FIELDS = Set.of(
            "password", "passwd", "token", "accesstoken", "refreshtoken", "authorization",
            "otp", "verificationcode", "onetimepassword", "secret");
    private static final Pattern SENSITIVE_ASSIGNMENT = Pattern.compile(
            "(?i)(\\b(?:password|passwd|access[_-]?token|refresh[_-]?token|token|authorization|otp|"
                    + "verification[_-]?code|one[_-]?time[_-]?password|secret)\\b\\s*[:=]\\s*)"
                    + "(?:\"[^\"]*\"|'[^']*'|Bearer\\s+[^\\s,;]+|[^\\s,;]+)");

    @Override
    public void customize(JsonWriter.Members<ILoggingEvent> members) {
        members.applyingValueProcessor(new JsonWriter.ValueProcessor<>() {
            @Override
            public Object processValue(JsonWriter.MemberPath path, Object value) {
                if (!(value instanceof String text)) {
                    return value;
                }
                if (isSensitiveField(path.toUnescapedString())) {
                    return REDACTED;
                }
                return redactAssignments(text);
            }
        });
    }

    static String redactAssignments(String value) {
        return SENSITIVE_ASSIGNMENT.matcher(value).replaceAll("$1" + REDACTED);
    }

    static boolean isSensitiveField(String path) {
        if (path == null || path.isBlank()) {
            return false;
        }
        String[] segments = path.split("[.\\[\\]]");
        for (String segment : segments) {
            String normalized = segment.replaceAll("[^A-Za-z0-9]", "").toLowerCase(Locale.ROOT);
            if (SENSITIVE_FIELDS.contains(normalized)) {
                return true;
            }
        }
        return false;
    }
}
