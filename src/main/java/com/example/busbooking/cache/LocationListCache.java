package com.example.busbooking.cache;

import com.example.busbooking.dto.location.response.LocationResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

@Component
public class LocationListCache {
    private static final Logger LOGGER = LoggerFactory.getLogger(LocationListCache.class);
    private static final String KEY = "busbooking:locations:list:v1";
    private static final Duration TTL = Duration.ofHours(24);
    private static final String INVALIDATED_PREFIX = "invalidated:";
    private static final TypeReference<List<LocationResponse>> LOCATION_LIST = new TypeReference<>() {};
    private static final RedisScript<Long> STORE_IF_UNCHANGED = RedisScript.of("""
            if (redis.call('GET', KEYS[1]) or '') ~= ARGV[1] then
                return 0
            end
            redis.call('SET', KEYS[1], ARGV[2], 'EX', ARGV[3])
            return 1
            """, Long.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    public LocationListCache(StringRedisTemplate redis, ObjectMapper json) {
        this.redis = redis;
        this.json = json;
    }

    public List<LocationResponse> get(Supplier<List<LocationResponse>> load) {
        String cached;
        try {
            cached = redis.opsForValue().get(KEY);
        } catch (DataAccessException error) {
            LOGGER.debug("Could not read the location list cache", error);
            return load.get();
        }
        if (cached != null && !cached.startsWith(INVALIDATED_PREFIX)) {
            try {
                return json.readValue(cached, LOCATION_LIST);
            } catch (JacksonException error) {
                LOGGER.warn("Could not deserialize the cached location list", error);
            }
        }

        List<LocationResponse> locations = load.get();
        try {
            redis.execute(STORE_IF_UNCHANGED, List.of(KEY), cached == null ? "" : cached,
                    json.writeValueAsString(locations), Long.toString(TTL.toSeconds()));
        } catch (DataAccessException | JacksonException error) {
            LOGGER.debug("Could not populate the location list cache", error);
        }
        return locations;
    }

    public void invalidateAfterCommit() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            invalidate();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                invalidate();
            }
        });
    }

    private void invalidate() {
        try {
            redis.opsForValue().set(KEY, INVALIDATED_PREFIX + UUID.randomUUID(), TTL);
        } catch (DataAccessException error) {
            LOGGER.warn("Could not invalidate the location list cache after a location change", error);
        }
    }
}
