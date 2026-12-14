package com.example.busbooking.security.ratelimit;

import com.example.busbooking.config.AuthRateLimitProperties;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import java.util.*;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;

class AuthRequestRateLimiterTest {
    private static final String LOGIN = "/api/auth/login";
    private static LettuceConnectionFactory connectionFactory;
    private static StringRedisTemplate redisTemplate;

    @BeforeAll
    static void connect() {
        var configuration = new RedisStandaloneConfiguration(
                System.getenv().getOrDefault("REDIS_HOST", "localhost"),
                Integer.parseInt(System.getenv().getOrDefault("REDIS_PORT", "6379")));
        configuration.setDatabase(1);
        connectionFactory = new LettuceConnectionFactory(configuration);
        connectionFactory.afterPropertiesSet();
        redisTemplate = new StringRedisTemplate(connectionFactory);
    }

    @AfterAll
    static void disconnect() { connectionFactory.destroy(); }

    @Test
    void enforcesQuotaPerIpAndEndpointAndResetsAtWindowBoundary() throws Exception {
        var authRateLimitProperties = properties();
        authRateLimitProperties.setLoginLimit(2);
        authRateLimitProperties.setWindowSeconds(1);
        var authRequestRateLimiter = new AuthRequestRateLimiter(authRateLimitProperties, redisTemplate);
        assertThat(authRequestRateLimiter.consume("192.0.2.1", LOGIN).allowed()).isTrue();
        assertThat(authRequestRateLimiter.consume("192.0.2.1", LOGIN).allowed()).isTrue();
        var denied = authRequestRateLimiter.consume("192.0.2.1", LOGIN);
        assertThat(denied.allowed()).isFalse();
        assertThat(denied.retryAfterSeconds()).isEqualTo(1);
        assertThat(authRequestRateLimiter.consume("192.0.2.2", LOGIN).allowed()).isTrue();
        assertThat(authRequestRateLimiter.consume("192.0.2.1", "/api/auth/register").allowed()).isTrue();
        Thread.sleep(1100);
        assertThat(authRequestRateLimiter.consume("192.0.2.1", LOGIN).allowed()).isTrue();
    }

    @Test
    void failsClosedWhenRedisIsUnavailable() {
        StringRedisTemplate unavailable = mock(StringRedisTemplate.class, invocation -> {
            throw new RedisConnectionFailureException("Redis is down");
        });
        var authRequestRateLimiter = new AuthRequestRateLimiter(properties(), unavailable);
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> authRequestRateLimiter.consume("ip1", LOGIN))
                    .isInstanceOf(RedisConnectionFailureException.class);
        }
        // The circuit is now open: rejected at once, without calling Redis again.
        assertThatThrownBy(() -> authRequestRateLimiter.consume("ip1", LOGIN))
                .isInstanceOf(CallNotPermittedException.class);
        assertThat(mockingDetails(unavailable).getInvocations()).hasSize(5);
    }

    @Test
    void concurrentRequestsNeverExceedTheQuota() throws Exception {
        var authRateLimitProperties = properties();
        authRateLimitProperties.setLoginLimit(5);
        var authRequestRateLimiter = new AuthRequestRateLimiter(authRateLimitProperties, redisTemplate);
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
        var authRateLimitProperties = properties(); authRateLimitProperties.setLoginLimit(0);
        assertThatThrownBy(() -> new AuthRequestRateLimiter(authRateLimitProperties, redisTemplate))
                .isInstanceOf(IllegalStateException.class);
        authRateLimitProperties.setLoginLimit(2); authRateLimitProperties.setWindowSeconds(-1);
        assertThatThrownBy(() -> new AuthRequestRateLimiter(authRateLimitProperties, redisTemplate))
                .isInstanceOf(IllegalStateException.class);
    }

    // Counters stay in Redis after a run, so every test uses its own keys.
    private static AuthRateLimitProperties properties() {
        var authRateLimitProperties = new AuthRateLimitProperties();
        authRateLimitProperties.setKeyPrefix("busbooking:test:ratelimit:" + UUID.randomUUID() + ":");
        return authRateLimitProperties;
    }
}
