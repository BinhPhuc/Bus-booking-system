package com.example.busbooking.security.ratelimit;

import com.example.busbooking.config.AuthRateLimitProperties;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import java.time.Duration;
import java.util.List;
import java.util.Objects;

/** Fixed-window counters in Redis, shared by every instance. */
@Slf4j
public final class AuthRequestRateLimiter {
    // One script, so the counter can never be left without an expiry and both backends count atomically.
    @SuppressWarnings("rawtypes")
    private static final RedisScript<List> COUNT_SCRIPT = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end
            return { count, redis.call('PTTL', KEYS[1]) }
            """, List.class);

    private final AuthRateLimitProperties authRateLimitProperties;
    private final StringRedisTemplate redisTemplate;
    private final CircuitBreaker circuitBreaker = createCircuitBreaker();

    public AuthRequestRateLimiter(AuthRateLimitProperties authRateLimitProperties,
                                  StringRedisTemplate redisTemplate) {
        authRateLimitProperties.validate();
        this.authRateLimitProperties = authRateLimitProperties;
        this.redisTemplate = redisTemplate;
    }

    /**
     * Throws DataAccessException when Redis cannot answer, or CallNotPermittedException while the circuit
     * is open: the quota is then unknown, not exceeded.
     */
    public Decision consume(String remoteAddress, String path) {
        int quota = authRateLimitProperties.quota(path);
        if (quota == 0) { return new Decision(true, 0); }
        String key = authRateLimitProperties.getKeyPrefix() + path + ":"
                + Objects.requireNonNullElse(remoteAddress, "unknown");
        String windowMillis = Long.toString(Duration.ofSeconds(authRateLimitProperties.getWindowSeconds()).toMillis());
        List<?> result = circuitBreaker.executeSupplier(
                () -> redisTemplate.execute(COUNT_SCRIPT, List.of(key), windowMillis));
        long count = (Long) result.get(0);
        if (count <= quota) { return new Decision(true, 0); }
        long remainingMillis = (Long) result.get(1);
        return new Decision(false, Math.max(1, (remainingMillis + 999) / 1000));
    }

    // Stops request threads from each waiting for the Redis timeout while Redis is down or very slow.
    private static CircuitBreaker createCircuitBreaker() {
        var circuitBreaker = CircuitBreaker.of("authRateLimit", CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50)
                .slowCallDurationThreshold(Duration.ofSeconds(1))
                .slowCallRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(5))
                .permittedNumberOfCallsInHalfOpenState(2)
                .recordExceptions(DataAccessException.class)
                .build());
        circuitBreaker.getEventPublisher().onStateTransition(event ->
                log.warn("Rate limiter circuit: {}", event.getStateTransition()));
        return circuitBreaker;
    }

    public record Decision(boolean allowed, long retryAfterSeconds) { }
}
