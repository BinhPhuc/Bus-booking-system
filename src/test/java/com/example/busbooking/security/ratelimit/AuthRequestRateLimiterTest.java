package com.example.busbooking.security.ratelimit;

import com.example.busbooking.config.AuthRateLimitProperties;
import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;

class AuthRequestRateLimiterTest {
    private static final String LOGIN = "/api/auth/login";

    @Test
    void enforcesQuotaPerIpAndEndpointAndResetsAtWindowBoundary() {
        var clock = new MutableClock();
        var authRateLimitProperties = new AuthRateLimitProperties();
        authRateLimitProperties.setLoginLimit(2);
        var authRequestRateLimiter = new AuthRequestRateLimiter(authRateLimitProperties, clock);
        assertThat(authRequestRateLimiter.consume("192.0.2.1", LOGIN).allowed()).isTrue();
        assertThat(authRequestRateLimiter.consume("192.0.2.1", LOGIN).allowed()).isTrue();
        var denied = authRequestRateLimiter.consume("192.0.2.1", LOGIN);
        assertThat(denied.allowed()).isFalse();
        assertThat(denied.retryAfterSeconds()).isEqualTo(60);
        assertThat(authRequestRateLimiter.consume("192.0.2.2", LOGIN).allowed()).isTrue();
        assertThat(authRequestRateLimiter.consume("192.0.2.1", "/api/auth/register").allowed()).isTrue();
        clock.advance(Duration.ofSeconds(59));
        assertThat(authRequestRateLimiter.consume("192.0.2.1", LOGIN).retryAfterSeconds()).isEqualTo(1);
        clock.advance(Duration.ofSeconds(1));
        assertThat(authRequestRateLimiter.consume("192.0.2.1", LOGIN).allowed()).isTrue();
    }

    @Test
    void capacityIsBoundedAndFailsClosedUntilCleanup() {
        var authRateLimitProperties = new AuthRateLimitProperties();
        authRateLimitProperties.setMaxKeys(2);
        var clock = new MutableClock();
        var authRequestRateLimiter = new AuthRequestRateLimiter(authRateLimitProperties, clock);
        assertThat(authRequestRateLimiter.consume("ip1", LOGIN).allowed()).isTrue();
        assertThat(authRequestRateLimiter.consume("ip2", LOGIN).allowed()).isTrue();
        assertThat(authRequestRateLimiter.consume("ip3", LOGIN).allowed()).isFalse();
        assertThat(authRequestRateLimiter.consume("ip1", "/api/auth/me").allowed()).isTrue();
        clock.advance(Duration.ofSeconds(60));
        assertThat(authRequestRateLimiter.consume("ip3", LOGIN).allowed()).isTrue();
    }

    @Test
    void concurrentRequestsNeverExceedTheQuota() throws Exception {
        var authRateLimitProperties = new AuthRateLimitProperties();
        authRateLimitProperties.setLoginLimit(5);
        var authRequestRateLimiter = new AuthRequestRateLimiter(authRateLimitProperties, new MutableClock());
        var executorService = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Boolean>> requests = new ArrayList<>();
            for (int i = 0; i < 40; i++) { requests.add(() -> authRequestRateLimiter.consume("same-ip", LOGIN).allowed()); }
            long allowed = 0;
            for (var future : executorService.invokeAll(requests, 5, TimeUnit.SECONDS)) {
                if (future.get(1, TimeUnit.SECONDS)) { allowed++; }
            }
            assertThat(allowed).isEqualTo(5);
        } finally { executorService.shutdownNow(); executorService.awaitTermination(5, TimeUnit.SECONDS); }
    }

    @Test
    void rejectsInvalidConfigurationInsteadOfDisablingProtection() {
        var authRateLimitProperties = new AuthRateLimitProperties(); authRateLimitProperties.setLoginLimit(0);
        assertThatThrownBy(() -> new AuthRequestRateLimiter(authRateLimitProperties, new MutableClock()))
                .isInstanceOf(IllegalStateException.class);
        authRateLimitProperties.setLoginLimit(2); authRateLimitProperties.setMaxKeys(0);
        assertThatThrownBy(() -> new AuthRequestRateLimiter(authRateLimitProperties, new MutableClock()))
                .isInstanceOf(IllegalStateException.class);
        authRateLimitProperties.setMaxKeys(10); authRateLimitProperties.setWindowSeconds(-1);
        assertThatThrownBy(() -> new AuthRequestRateLimiter(authRateLimitProperties, new MutableClock()))
                .isInstanceOf(IllegalStateException.class);
    }

    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-10-22T00:00:00Z");
        public ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(ZoneId zone) { return Clock.fixed(now, zone); }
        public Instant instant() { return now; }
        void advance(Duration amount) { now = now.plus(amount); }
    }
}
