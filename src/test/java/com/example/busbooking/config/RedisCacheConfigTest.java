package com.example.busbooking.config;

import com.example.busbooking.cache.CachePolicy;
import com.example.busbooking.entity.LocationEntity;
import com.example.busbooking.repository.BookingRepository;
import com.example.busbooking.repository.LocationRepository;
import com.example.busbooking.repository.RouteRepository;
import com.example.busbooking.repository.TripRepository;
import com.example.busbooking.repository.VehicleRepository;
import com.example.busbooking.service.LocationService;
import com.example.busbooking.service.TripService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import tools.jackson.databind.json.JsonMapper;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class RedisCacheConfigTest {

    @Test void unavailableRedisStillServesBothSearchesFromTheDatabase() {
        var redis = mock(RedisConnectionFactory.class);
        when(redis.getConnection()).thenThrow(new RedisConnectionFailureException("offline"));
        var locations = mock(LocationRepository.class);
        when(locations.search("", Pageable.unpaged())).thenReturn(
                new PageImpl<>(List.of(new LocationEntity("Origin", "Province", "Address"))));
        var trips = mock(TripRepository.class);
        var page = PageRequest.of(0, 10);
        when(trips.search(isNull(), isNull(), isNull(), isNull(), any(), eq(page))).thenReturn(Page.empty(page));

        new ApplicationContextRunner()
                .withUserConfiguration(RedisCacheConfig.class, TimeConfig.class, CachePolicy.class,
                        LocationService.class, TripService.class)
                .withBean(JsonMapper.class, JsonMapper::shared)
                .withBean(RedisConnectionFactory.class, () -> redis)
                .withBean(LocationRepository.class, () -> locations)
                .withBean(TripRepository.class, () -> trips)
                .withBean(RouteRepository.class, () -> mock(RouteRepository.class))
                .withBean(VehicleRepository.class, () -> mock(VehicleRepository.class))
                .withBean(BookingRepository.class, () -> mock(BookingRepository.class))
                .run(context -> {
                    assertThat(context.getBean(LocationService.class).list(null)).singleElement()
                            .satisfies(location -> assertThat(location.name()).isEqualTo("Origin"));
                    assertThat(context.getBean(TripService.class).searchTrips(null, null, null, page).content()).isEmpty();
                    verify(redis, atLeast(2)).getConnection();
                });
    }
}
