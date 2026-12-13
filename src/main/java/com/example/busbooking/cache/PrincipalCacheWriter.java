package com.example.busbooking.cache;

import lombok.RequiredArgsConstructor;
import lombok.experimental.Delegate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.cache.RedisCacheWriter;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.function.Supplier;

@Slf4j
@RequiredArgsConstructor
public final class PrincipalCacheWriter implements RedisCacheWriter {
    @Delegate(excludes = DeprecatedMethods.class)
    private final RedisCacheWriter redisCacheWriter;

    private interface DeprecatedMethods {
        void remove(String name, byte[] key);
        void clean(String name, byte[] pattern);
    }

    // Spring Data locks by cache name. Scope the lock to one principal for both load and eviction.
    @Override
    public byte[] get(String name, byte[] key, Supplier<byte[]> loader, Duration ttl, boolean timeToIdle) {
        try {
            return redisCacheWriter.get(new String(key, StandardCharsets.UTF_8), key, loader, ttl, timeToIdle);
        } catch (DataAccessException failure) {
            // Spring's sync fallback can mask an authentication rejection with the original Redis error.
            log.debug("Redis unavailable while loading a principal", failure);
            return loader.get();
        }
    }

    @Override
    public void evict(String name, byte[] key) {
        try {
            redisCacheWriter.evict(new String(key, StandardCharsets.UTF_8), key);
        } catch (DataAccessException failure) {
            // A transaction-aware eviction can run after commit, outside the cache error handler.
            log.warn("Principal eviction failed after role change. The entry will expire at its TTL", failure);
        }
    }
}
