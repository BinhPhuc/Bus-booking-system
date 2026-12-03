package com.example.busbooking.api.concurrency;

import org.springframework.boot.context.properties.ConfigurationProperties;
import java.time.Duration;

@ConfigurationProperties(prefix = "booking.concurrency")
public class BookingConcurrencyProperties {
    // Keep this below the connection pool size so other requests always find a free connection.
    private int maxConcurrent = 6;
    private Duration acquireTimeout = Duration.ofMillis(500);

    public int getMaxConcurrent() { return maxConcurrent; }
    public void setMaxConcurrent(int value) { maxConcurrent = value; }
    public Duration getAcquireTimeout() { return acquireTimeout; }
    public void setAcquireTimeout(Duration value) { acquireTimeout = value; }

    public void validate() {
        if (maxConcurrent < 1 || acquireTimeout == null || acquireTimeout.isNegative()) {
            throw new IllegalStateException("Invalid booking concurrency configuration");
        }
    }
}
