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
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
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
    private final ApplicationContextRunner applicationContextRunner = new ApplicationContextRunner()
            .withInitializer(context -> context.getBeanFactory().setConversionService(new ApplicationConversionService()))
            .withUserConfiguration(RedisCacheConfig.class, TimeConfig.class, CachePolicy.class)
            .withBean(SimpleMeterRegistry.class, SimpleMeterRegistry::new)
            .withBean(JsonMapper.class, JsonMapper::shared);

    @Test void zeroTtlBypassesRedis() {
        var redisConnectionFactory = mock(RedisConnectionFactory.class);
        var userRepository = mock(UserRepository.class);
        var userEntity = new UserEntity(42L, "User", "user@example.com", "hash", "0901234567",
                new RoleEntity(1L, RoleName.USER), UserStatus.ACTIVE, true);
        when(userRepository.findById(42L)).thenReturn(Optional.of(userEntity));
        applicationContextRunner.withUserConfiguration(CurrentUserLoader.class)
                .withPropertyValues("auth.principal-cache.ttl=0")
                .withBean(RedisConnectionFactory.class, () -> redisConnectionFactory)
                .withBean(UserRepository.class, () -> userRepository)
                .run(context -> {
                    var currentUserLoader = context.getBean(CurrentUserLoader.class);
                    currentUserLoader.loadById(42L);
                    currentUserLoader.loadById(42L);
                    verify(userRepository, times(2)).findById(42L);
                    verify(redisConnectionFactory, never()).getConnection();
                });
    }

    @Test void unavailableRedisStillChecksAccountEligibilityInTheDatabase() {
        var redisConnectionFactory = mock(RedisConnectionFactory.class);
        when(redisConnectionFactory.getConnection()).thenThrow(new RedisConnectionFailureException("offline"));
        var userRepository = mock(UserRepository.class);
        var roleEntity = new RoleEntity(1L, RoleName.USER);
        when(userRepository.findById(42L)).thenReturn(Optional.of(new UserEntity(42L, "User", "user@example.com",
                "hash", "0901234567", roleEntity, UserStatus.ACTIVE, true)))
                .thenReturn(Optional.of(new UserEntity(42L, "User", "user@example.com",
                        "hash", "0901234567", roleEntity, UserStatus.INACTIVE, true)));

        applicationContextRunner.withUserConfiguration(CurrentUserLoader.class)
                .withBean(RedisConnectionFactory.class, () -> redisConnectionFactory)
                .withBean(UserRepository.class, () -> userRepository)
                .run(context -> {
                    var currentUserLoader = context.getBean(CurrentUserLoader.class);
                    assertThat(currentUserLoader.loadById(42L).role()).isEqualTo(RoleName.USER);
                    assertThatThrownBy(() -> currentUserLoader.loadById(42L)).isInstanceOf(JwtAuthenticationException.class);
                    verify(userRepository, times(2)).findById(42L);
                    verify(redisConnectionFactory, atLeastOnce()).getConnection();
                });
    }

    @Test void unavailableRedisStillServesBothSearchesFromTheDatabase() {
        var redisConnectionFactory = mock(RedisConnectionFactory.class);
        when(redisConnectionFactory.getConnection()).thenThrow(new RedisConnectionFailureException("offline"));
        var locationRepository = mock(LocationRepository.class);
        when(locationRepository.search("", Pageable.unpaged())).thenReturn(
                new PageImpl<>(List.of(new LocationEntity("Origin", "Province", "Address"))));
        var tripRepository = mock(TripRepository.class);
        var page = PageRequest.of(0, 10);
        when(tripRepository.search(isNull(), isNull(), isNull(), isNull(), any(), eq(page))).thenReturn(Page.empty(page));

        applicationContextRunner.withUserConfiguration(LocationService.class, TripService.class)
                .withBean(RedisConnectionFactory.class, () -> redisConnectionFactory)
                .withBean(LocationRepository.class, () -> locationRepository)
                .withBean(TripRepository.class, () -> tripRepository)
                .withBean(RouteRepository.class, () -> mock(RouteRepository.class))
                .withBean(VehicleRepository.class, () -> mock(VehicleRepository.class))
                .withBean(BookingRepository.class, () -> mock(BookingRepository.class))
                .run(context -> {
                    assertThat(context.getBean(LocationService.class).list(null)).singleElement()
                            .satisfies(location -> assertThat(location.name()).isEqualTo("Origin"));
                    assertThat(context.getBean(TripService.class).searchTrips(null, null, null, page).content()).isEmpty();
                    verify(redisConnectionFactory, atLeast(2)).getConnection();
                });
    }
}
