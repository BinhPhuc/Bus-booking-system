package com.example.busbooking.controller;

import com.example.busbooking.repository.LocationRepository;
import com.example.busbooking.security.JwtService;
import com.example.busbooking.service.LocationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"redis.read.max-fallbacks=1", "redis.read.open-duration=1m",
        "auth.principal-cache.ttl=60s"})
@ActiveProfiles("test")
@AutoConfigureMockMvc
class RedisReadFallbackHttpTest {
    @Autowired MockMvc mockMvc;
    @Autowired JwtService jwtService;
    @Autowired LocationService locationService;
    @MockitoBean LettuceConnectionFactory lettuceConnectionFactory;
    @MockitoBean LocationRepository locationRepository;

    @Test
    void allThreeCachesShareTheCircuitAndRejectExcessFallbacksBeforeMvcAndInControllers() throws Exception {
        when(lettuceConnectionFactory.getConnection()).thenThrow(new RedisConnectionFailureException("offline"));
        String bearer = "Bearer " + jwtService.issue(Long.MAX_VALUE).value();
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(get("/api/trips")).andExpect(status().isOk());
        }
        verify(lettuceConnectionFactory, times(5)).getConnection();

        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        when(locationRepository.search("", Pageable.unpaged())).thenAnswer(invocation -> {
            started.countDown();
            assertThat(release.await(10, TimeUnit.SECONDS)).isTrue();
            return Page.empty();
        });
        try (var executor = Executors.newSingleThreadExecutor()) {
            var request = executor.submit(() -> locationService.list(null));
            try {
                assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
                for (var read : new String[]{"/api/trips", "/api/locations", "/api/users/me/bookings"}) {
                    var getRequest = get(read);
                    if (read.startsWith("/api/users/")) {
                        getRequest.header("Authorization", bearer);
                    }
                    mockMvc.perform(getRequest)
                            .andExpect(status().isServiceUnavailable())
                            .andExpect(header().string("Retry-After", "1"))
                            .andExpect(jsonPath("$.error").value("DATABASE_BUSY"));
                }
            } finally {
                release.countDown();
            }
            assertThat(request.get(5, TimeUnit.SECONDS)).isEmpty();
        }
        // An absent user still gets 401 once a permit is free. The failed lookup releases it again.
        mockMvc.perform(get("/api/users/me/bookings").header("Authorization", bearer))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/trips")).andExpect(status().isOk());
        verify(locationRepository, times(1)).search("", Pageable.unpaged());
        verify(lettuceConnectionFactory, times(5)).getConnection();
    }
}
