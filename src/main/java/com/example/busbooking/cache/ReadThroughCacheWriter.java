package com.example.busbooking.cache;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Delegate;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import java.time.Duration;

@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class ReadThroughCacheWriter implements RedisCacheWriter {
    @Delegate(excludes = DeprecatedMethods.class)
    private final RedisCacheWriter redisCacheWriter;

    // Let Spring's legacy aliases call evict and clear on this writer.
    private interface DeprecatedMethods {
        void remove(String name, byte[] key);
        void clean(String name, byte[] pattern);
    }

    public static RedisCacheWriter forTrips(RedisConnectionFactory redisConnectionFactory) {
        return new ReadThroughCacheWriter(RedisCacheWriter.nonLockingRedisCacheWriter(redisConnectionFactory));
    }

    @Override
    public void put(String name, byte[] key, byte[] value, Duration ttl) {
        // A slower search must not overwrite a page already cached by another request.
        redisCacheWriter.putIfAbsent(name, key, value, ttl);
    }
}
