package com.example.busbooking.config;

import com.example.busbooking.cache.CachePolicy;
import com.example.busbooking.cache.PrincipalCacheWriter;
// import com.example.busbooking.cache.ReadThroughCacheWriter;
import com.example.busbooking.dto.common.PageResponse;
import com.example.busbooking.dto.location.response.LocationResponse;
import com.example.busbooking.dto.trip.response.TripResponse;
import com.example.busbooking.security.AuthenticatedPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;

@Configuration
@EnableCaching
public class RedisCacheConfig implements CachingConfigurer {

    @Bean(name = "redisCacheManager")
    @Primary
    public RedisCacheManager redisCacheManager(
            RedisConnectionFactory redisConnectionFactory, ObjectMapper objectMapper) {
        var type = objectMapper.getTypeFactory().constructParametricType(PageResponse.class, TripResponse.class);
        var jacksonJsonRedisSerializer = new JacksonJsonRedisSerializer<PageResponse<TripResponse>>(objectMapper, type);
        var redisCacheConfiguration = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(CachePolicy.TRIP_TTL)
                .computePrefixWith(name -> "busbooking:trips:search:v1:")
                .serializeValuesWith(SerializationPair.fromSerializer(jacksonJsonRedisSerializer))
                .disableCachingNullValues();
        return RedisCacheManager.builder(redisConnectionFactory)
                .cacheDefaults(redisCacheConfiguration)
                .transactionAware()
                .build();
    }

    @Bean
    public CacheManager principalRedisCacheManager(
            RedisConnectionFactory redisConnectionFactory, ObjectMapper objectMapper,
            @Value("${auth.principal-cache.ttl:60s}") Duration ttl) {
        if (ttl.isNegative()) { throw new IllegalArgumentException("auth.principal-cache.ttl must not be negative"); }
        // In Redis a zero TTL means no expiry. Here it must disable caching entirely.
        if (ttl.isZero()) { return new NoOpCacheManager(); }

        var jacksonJsonRedisSerializer = new JacksonJsonRedisSerializer<>(objectMapper, AuthenticatedPrincipal.class);
        var redisCacheConfiguration = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(ttl)
                .computePrefixWith(name -> "busbooking:auth:principal:v2:")
                .serializeValuesWith(SerializationPair.fromSerializer(jacksonJsonRedisSerializer))
                .disableCachingNullValues();
        return RedisCacheManager.builder(new PrincipalCacheWriter(lockingWriter(redisConnectionFactory)))
                .cacheDefaults(redisCacheConfiguration)
                .transactionAware()
                .build();
    }

    @Bean(name = "locationRedisCacheManager")
    public RedisCacheManager locationRedisCacheManager(
            RedisConnectionFactory redisConnectionFactory, ObjectMapper objectMapper) {
        var type = objectMapper.getTypeFactory().constructCollectionType(List.class, LocationResponse.class);
        var jacksonJsonRedisSerializer = new JacksonJsonRedisSerializer<List<LocationResponse>>(objectMapper, type);
        var redisCacheConfiguration = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofHours(24))
                .computePrefixWith(name -> "busbooking:locations:")
                .serializeValuesWith(SerializationPair.fromSerializer(jacksonJsonRedisSerializer))
                .disableCachingNullValues();

        // return RedisCacheManager.builder(ReadThroughCacheWriter.forLocations(redisConnectionFactory))
        return RedisCacheManager.builder(lockingWriter(redisConnectionFactory))
                .cacheDefaults(redisCacheConfiguration)
                .transactionAware()
                .build();
    }

    // Evictions wait for in-flight @Cacheable(sync = true) loads on either backend.
    private RedisCacheWriter lockingWriter(RedisConnectionFactory redisConnectionFactory) {
        return RedisCacheWriter.create(redisConnectionFactory, options -> options.immediateWrites()
                .enableLocking(lock -> lock.lockTimeout(RedisCacheWriter.TtlFunction.just(Duration.ofSeconds(30)))));
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new LoggingCacheErrorHandler();
    }
}
