package com.example.busbooking.config;

import com.example.busbooking.cache.CachePolicy;
import com.example.busbooking.entity.LocationEntity;
import com.example.busbooking.entity.RoleEntity;
import com.example.busbooking.entity.UserEntity;
import com.example.busbooking.enums.RoleName;
import com.example.busbooking.enums.UserStatus;
import com.example.busbooking.exception.JwtAuthenticationException;
import com.example.busbooking.repository.BookingRepository;
import com.example.busbooking.repository.LocationRepository;
import com.example.busbooking.repository.RouteRepository;
import com.example.busbooking.repository.TripRepository;
import com.example.busbooking.repository.UserRepository;
import com.example.busbooking.repository.VehicleRepository;
import com.example.busbooking.security.CurrentUserLoader;
import com.example.busbooking.service.LocationService;
import com.example.busbooking.service.TripService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import tools.jackson.databind.json.JsonMapper;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class RedisCacheConfigTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(context -> context.getBeanFactory().setConversionService(new ApplicationConversionService()))
            .withUserConfiguration(RedisCacheConfig.class)
            .withBean(JsonMapper.class, JsonMapper::shared);

    @Test void zeroTtlBypassesRedis() {
        var redis = mock(RedisConnectionFactory.class);
        var users = mock(UserRepository.class);
        var user = new UserEntity(42L, "User", "user@example.com", "hash", "0901234567",
                new RoleEntity(1L, RoleName.USER), UserStatus.ACTIVE, true);
        when(users.findById(42L)).thenReturn(Optional.of(user));
        runner.withUserConfiguration(CurrentUserLoader.class)
                .withPropertyValues("auth.principal-cache.ttl=0")
                .withBean(RedisConnectionFactory.class, () -> redis)
                .withBean(UserRepository.class, () -> users)
                .run(context -> {
                    var loader = context.getBean(CurrentUserLoader.class);
                    loader.loadById(42L);
                    loader.loadById(42L);
                    verify(users, times(2)).findById(42L);
                    verify(redis, never()).getConnection();
                });
    }

    @Test void unavailableRedisStillChecksAccountEligibilityInTheDatabase() {
        var redis = mock(RedisConnectionFactory.class);
        when(redis.getConnection()).thenThrow(new RedisConnectionFailureException("offline"));
        var users = mock(UserRepository.class);
        var role = new RoleEntity(1L, RoleName.USER);
        when(users.findById(42L)).thenReturn(Optional.of(new UserEntity(42L, "User", "user@example.com",
                "hash", "0901234567", role, UserStatus.ACTIVE, true)))
                .thenReturn(Optional.of(new UserEntity(42L, "User", "user@example.com",
                        "hash", "0901234567", role, UserStatus.INACTIVE, true)));

        runner.withUserConfiguration(CurrentUserLoader.class)
                .withBean(RedisConnectionFactory.class, () -> redis)
                .withBean(UserRepository.class, () -> users)
                .run(context -> {
                    var loader = context.getBean(CurrentUserLoader.class);
                    assertThat(loader.loadById(42L).role()).isEqualTo(RoleName.USER);
                    assertThatThrownBy(() -> loader.loadById(42L)).isInstanceOf(JwtAuthenticationException.class);
                    verify(users, times(2)).findById(42L);
                    verify(redis, atLeastOnce()).getConnection();
                });
    }

    @Test void unavailableRedisStillServesBothSearchesFromTheDatabase() {
        var redis = mock(RedisConnectionFactory.class);
        when(redis.getConnection()).thenThrow(new RedisConnectionFailureException("offline"));
        var locations = mock(LocationRepository.class);
        when(locations.search("", Pageable.unpaged())).thenReturn(
                new PageImpl<>(List.of(new LocationEntity("Origin", "Province", "Address"))));
        var trips = mock(TripRepository.class);
        var page = PageRequest.of(0, 10);
        when(trips.search(isNull(), isNull(), isNull(), isNull(), any(), eq(page))).thenReturn(Page.empty(page));

        runner.withUserConfiguration(TimeConfig.class, CachePolicy.class,
                        LocationService.class, TripService.class)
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
