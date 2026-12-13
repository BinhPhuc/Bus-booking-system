package com.example.busbooking.cache;

// Temporarily disabled. Restore this block and the two writer builders in RedisCacheConfig together.
/*
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Delegate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import java.time.Duration;

@Slf4j
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class ReadThroughCacheWriter implements RedisCacheWriter {
    @Delegate(excludes = DeprecatedMethods.class)
    private final RedisCacheWriter writer;

    // Let Spring's legacy aliases call evict and clear on this writer.
    private interface DeprecatedMethods {
        void remove(String name, byte[] key);
        void clean(String name, byte[] pattern);
    }

    public static RedisCacheWriter forTrips(RedisConnectionFactory factory) {
        return new ReadThroughCacheWriter(RedisCacheWriter.nonLockingRedisCacheWriter(factory));
    }

    public static RedisCacheWriter forLocations(RedisConnectionFactory factory) {
        // With @Cacheable(sync = true), eviction waits for a list being loaded on either backend.
        var writer = RedisCacheWriter.create(factory, config -> config.enableLocking(
                lock -> lock.lockTimeout(TtlFunction.just(Duration.ofSeconds(30)))));
        return new ReadThroughCacheWriter(writer);
    }

    @Override
    public void put(String name, byte[] key, byte[] value, Duration ttl) {
        // A slower search must not overwrite a page already cached by another request.
        writer.putIfAbsent(name, key, value, ttl);
    }

    @Override
    public void evict(String name, byte[] key) {
        // Deferred evictions run after commit, outside Spring's cache error handler.
        try {
            writer.evictIfPresent(name, key);
        } catch (DataAccessException error) {
            log.warn("Failed to evict from cache {}", name, error);
        }
    }
}
*/
