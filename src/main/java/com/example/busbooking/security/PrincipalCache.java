package com.example.busbooking.security;

import com.example.busbooking.domain.enums.RoleName;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Short-lived Redis copy of the identity the JWT filter needs on every authenticated request.
 * Only accounts that passed the loader's checks are stored; a rejected account is never cached.
 * A change made outside the application (direct SQL) is seen after at most one TTL.
 */
@Component
public class PrincipalCache {
    private static final Logger LOGGER = LoggerFactory.getLogger(PrincipalCache.class);
    private static final String KEY_PREFIX = "busbooking:auth:principal:v1:";
    private static final String INVALIDATED_PREFIX = "invalidated:";
    private static final char SEPARATOR = '|';
    // A read that started before an eviction must not write its older value back.
    private static final RedisScript<Long> STORE_IF_UNCHANGED = RedisScript.of("""
            if (redis.call('GET', KEYS[1]) or '') ~= ARGV[1] then
                return 0
            end
            redis.call('SET', KEYS[1], ARGV[2], 'PX', ARGV[3])
            return 1
            """, Long.class);

    private final StringRedisTemplate redis;
    private final Duration ttl;

    public PrincipalCache(StringRedisTemplate redis, @Value("${auth.principal-cache.ttl:60s}") Duration ttl) {
        if (ttl == null || ttl.isNegative()) {
            throw new IllegalArgumentException("auth.principal-cache.ttl must not be negative");
        }
        this.redis = redis;
        this.ttl = ttl;
    }

    /** A cache that always loads; used when the TTL is zero and by tests that need no Redis. */
    public static PrincipalCache disabled() { return new PrincipalCache(null, Duration.ZERO); }

    public AuthenticatedPrincipal get(Long userId, Supplier<AuthenticatedPrincipal> load) {
        if (ttl.isZero()) { return load.get(); }
        String key = KEY_PREFIX + userId;
        String cached;
        try {
            cached = redis.opsForValue().get(key);
        } catch (DataAccessException error) {
            LOGGER.debug("Could not read the principal cache", error);
            return load.get();
        }
        if (cached != null && !cached.startsWith(INVALIDATED_PREFIX)) {
            AuthenticatedPrincipal principal = decode(userId, cached);
            if (principal != null) { return principal; }
        }

        AuthenticatedPrincipal principal = load.get();
        try {
            redis.execute(STORE_IF_UNCHANGED, List.of(key), cached == null ? "" : cached,
                    principal.role().name() + SEPARATOR + principal.email(), Long.toString(ttl.toMillis()));
        } catch (DataAccessException error) {
            LOGGER.debug("Could not populate the principal cache", error);
        }
        return principal;
    }

    public void evictAfterCommit(Long userId) {
        if (ttl.isZero() || userId == null) { return; }
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            evict(userId);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                evict(userId);
            }
        });
    }

    private void evict(Long userId) {
        try {
            redis.opsForValue().set(KEY_PREFIX + userId, INVALIDATED_PREFIX + UUID.randomUUID(), ttl);
        } catch (DataAccessException error) {
            LOGGER.warn("Could not evict the cached principal of user {}; it expires within {}", userId, ttl, error);
        }
    }

    private AuthenticatedPrincipal decode(Long userId, String cached) {
        int separator = cached.indexOf(SEPARATOR);
        if (separator <= 0 || separator == cached.length() - 1) { return null; }
        try {
            return new AuthenticatedPrincipal(userId, cached.substring(separator + 1),
                    RoleName.valueOf(cached.substring(0, separator)));
        } catch (IllegalArgumentException unknownRole) {
            LOGGER.warn("Ignoring an unreadable cached principal for user {}", userId);
            return null;
        }
    }
}
