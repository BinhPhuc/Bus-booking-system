package com.example.busbooking.config;

import com.example.busbooking.cache.CachePolicy;
import com.example.busbooking.cache.PrincipalCacheWriter;
import com.example.busbooking.cache.ReadThroughCacheWriter;
import com.example.busbooking.cache.RedisReadCache;
import com.example.busbooking.cache.RedisReadCircuit;
import com.example.busbooking.cache.TripSearchCache;
import com.example.busbooking.dto.common.PageResponse;
import com.example.busbooking.dto.location.response.LocationResponse;
import com.example.busbooking.dto.trip.response.TripResponse;
import com.example.busbooking.security.AuthenticatedPrincipal;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.Cache;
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
import java.util.function.UnaryOperator;

@Configuration
@EnableCaching
public class RedisCacheConfig implements CachingConfigurer {

    @Bean
    public RedisReadCircuit redisReadCircuit(
            @Value("${redis.read.max-fallbacks:3}") int maxFallbacks,
            @Value("${redis.read.slow-call:1s}") Duration slowCall,
            @Value("${redis.read.open-duration:5s}") Duration openDuration,
            MeterRegistry meterRegistry) {
        return new RedisReadCircuit(maxFallbacks, slowCall, openDuration, meterRegistry);
    }

    @Bean(name = "redisCacheManager")
    @Primary
    public RedisCacheManager redisCacheManager(
            RedisConnectionFactory redisConnectionFactory, ObjectMapper objectMapper,
            RedisReadCircuit redisReadCircuit, CachePolicy cachePolicy) {
        var type = objectMapper.getTypeFactory().constructParametricType(PageResponse.class, TripResponse.class);
        var jacksonJsonRedisSerializer = new JacksonJsonRedisSerializer<PageResponse<TripResponse>>(objectMapper, type);
        var redisCacheConfiguration = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(CachePolicy.TRIP_TTL)
                .computePrefixWith(name -> "busbooking:trips:search:v1:")
                .serializeValuesWith(SerializationPair.fromSerializer(jacksonJsonRedisSerializer))
                .disableCachingNullValues();
        return readCacheManager(ReadThroughCacheWriter.forTrips(redisConnectionFactory),
                redisCacheConfiguration, cache -> new TripSearchCache(cache, redisReadCircuit, cachePolicy));
    }

    @Bean
    public CacheManager principalRedisCacheManager(
            RedisConnectionFactory redisConnectionFactory, ObjectMapper objectMapper,
            RedisReadCircuit redisReadCircuit, @Value("${auth.principal-cache.ttl:60s}") Duration ttl) {
        if (ttl.isNegative()) { throw new IllegalArgumentException("auth.principal-cache.ttl must not be negative"); }
        // In Redis a zero TTL means no expiry. Here it must disable caching entirely.
        if (ttl.isZero()) { return new NoOpCacheManager(); }

        var jacksonJsonRedisSerializer = new JacksonJsonRedisSerializer<>(objectMapper, AuthenticatedPrincipal.class);
        var redisCacheConfiguration = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(ttl)
                .computePrefixWith(name -> "busbooking:auth:principal:v2:")
                .serializeValuesWith(SerializationPair.fromSerializer(jacksonJsonRedisSerializer))
                .disableCachingNullValues();
        return readCacheManager(new PrincipalCacheWriter(lockingWriter(redisConnectionFactory)),
                redisCacheConfiguration, cache -> new RedisReadCache(cache, redisReadCircuit));
    }

    @Bean(name = "locationRedisCacheManager")
    public RedisCacheManager locationRedisCacheManager(
            RedisConnectionFactory redisConnectionFactory, ObjectMapper objectMapper,
            RedisReadCircuit redisReadCircuit) {
        var type = objectMapper.getTypeFactory().constructCollectionType(List.class, LocationResponse.class);
        var jacksonJsonRedisSerializer = new JacksonJsonRedisSerializer<List<LocationResponse>>(objectMapper, type);
        var redisCacheConfiguration = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofHours(24))
                .computePrefixWith(name -> "busbooking:locations:")
                .serializeValuesWith(SerializationPair.fromSerializer(jacksonJsonRedisSerializer))
                .disableCachingNullValues();

        return readCacheManager(lockingWriter(redisConnectionFactory),
                redisCacheConfiguration, cache -> new RedisReadCache(cache, redisReadCircuit));
    }

    private RedisCacheManager readCacheManager(RedisCacheWriter redisCacheWriter,
                                               RedisCacheConfiguration redisCacheConfiguration,
                                               UnaryOperator<Cache> decorator) {
        return new RedisCacheManager(redisCacheWriter, redisCacheConfiguration) {
            @Override
            protected Cache decorateCache(Cache cache) {
                return decorator.apply(cache);
            }
        };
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
