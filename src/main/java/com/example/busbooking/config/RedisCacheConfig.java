package com.example.busbooking.config;

import com.example.busbooking.cache.CachePolicy;
// import com.example.busbooking.cache.ReadThroughCacheWriter;
import com.example.busbooking.dto.common.PageResponse;
import com.example.busbooking.dto.location.response.LocationResponse;
import com.example.busbooking.dto.trip.response.TripResponse;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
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
    public RedisCacheManager redisCacheManager(RedisConnectionFactory connectionFactory, ObjectMapper mapper) {
        var type = mapper.getTypeFactory().constructParametricType(PageResponse.class, TripResponse.class);
        var serializer = new JacksonJsonRedisSerializer<PageResponse<TripResponse>>(mapper, type);
        var config = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(CachePolicy.TRIP_TTL)
                .computePrefixWith(name -> "busbooking:trips:search:v1:")
                .serializeValuesWith(SerializationPair.fromSerializer(serializer))
                .disableCachingNullValues();
        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(config)
                .transactionAware()
                .build();
    }

    @Bean(name = "locationRedisCacheManager")
    public RedisCacheManager locationRedisCacheManager(RedisConnectionFactory connectionFactory, ObjectMapper mapper) {
        var type = mapper.getTypeFactory().constructCollectionType(List.class, LocationResponse.class);
        var serializer = new JacksonJsonRedisSerializer<List<LocationResponse>>(mapper, type);
        var config = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofHours(24))
                .computePrefixWith(name -> "busbooking:locations:")
                .serializeValuesWith(SerializationPair.fromSerializer(serializer))
                .disableCachingNullValues();

        // Wait for any in-flight list load before evicting after an admin change.
        var writer = RedisCacheWriter.create(connectionFactory, options -> options.immediateWrites()
                .enableLocking(lock -> lock.lockTimeout(RedisCacheWriter.TtlFunction.just(Duration.ofSeconds(30)))));
        // return RedisCacheManager.builder(ReadThroughCacheWriter.forLocations(connectionFactory))
        return RedisCacheManager.builder(writer)
                .cacheDefaults(config)
                .transactionAware()
                .build();
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new LoggingCacheErrorHandler();
    }
}
