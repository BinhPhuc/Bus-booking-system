package com.example.busbooking.cache;

import com.example.busbooking.dto.common.PageResponse;
import com.example.busbooking.dto.trip.response.TripResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.function.Supplier;

@Component
public class TripSearchCache {
    private static final Logger LOGGER = LoggerFactory.getLogger(TripSearchCache.class);
    private static final String KEY_PREFIX = "busbooking:trips:search:v1:";
    private static final Duration TTL = Duration.ofSeconds(45);
    private static final ZoneId TRIP_TIME_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final TypeReference<PageResponse<TripResponse>> TRIP_PAGE = new TypeReference<>() {};

    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final Clock clock;

    public TripSearchCache(StringRedisTemplate redis, ObjectMapper json, Clock clock) {
        this.redis = redis;
        this.json = json;
        this.clock = clock;
    }

    public PageResponse<TripResponse> get(Long originId, Long destinationId, LocalDate departureDate,
                                          PageRequest page, Supplier<PageResponse<TripResponse>> load) {
        String key = KEY_PREFIX + originId + ":" + destinationId + ":" + departureDate
                + ":" + page.getPageNumber() + ":" + page.getPageSize();
        try {
            String cached = redis.opsForValue().get(key);
            if (cached != null) {
                return json.readValue(cached, TRIP_PAGE);
            }
        } catch (DataAccessException error) {
            LOGGER.debug("Could not read the trip search cache", error);
            return load.get();
        } catch (JacksonException error) {
            LOGGER.warn("Could not deserialize the cached trip search result", error);
        }

        PageResponse<TripResponse> result = load.get();
        LocalDateTime expiresAt = LocalDateTime.ofInstant(clock.instant().plus(TTL), TRIP_TIME_ZONE);
        if (result.content().stream().allMatch(trip -> trip.departureTime().isAfter(expiresAt))) {
            try {
                redis.opsForValue().setIfAbsent(key, json.writeValueAsString(result), TTL);
            } catch (DataAccessException | JacksonException error) {
                LOGGER.debug("Could not populate the trip search cache", error);
            }
        }
        return result;
    }
}
