package com.example.busbooking.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import java.time.Duration;

@ConfigurationProperties(prefix = "booking.concurrency")
@Getter
@Setter
public class BookingConcurrencyProperties {
    // Keep this below the connection pool size so other requests always find a free connection.
    private int maxConcurrent = 6;
    private Duration acquireTimeout = Duration.ofMillis(500);

    public void validate() {
        if (maxConcurrent < 1 || acquireTimeout == null || acquireTimeout.isNegative()) {
            throw new IllegalStateException("Invalid booking concurrency configuration");
        }
    }
}
