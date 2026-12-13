package com.example.busbooking.cache;

import com.example.busbooking.dto.common.PageResponse;
import com.example.busbooking.dto.trip.response.TripResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Component
@RequiredArgsConstructor
public class CachePolicy {
    public static final Duration TRIP_TTL = Duration.ofSeconds(45);
    private final Clock clock;

    public boolean hasImminentDeparture(PageResponse<TripResponse> page) {
        var expiresAt = LocalDateTime.ofInstant(clock.instant().plus(TRIP_TTL), ZoneId.of("Asia/Ho_Chi_Minh"));
        return page.content().stream().anyMatch(trip -> !trip.departureTime().isAfter(expiresAt));
    }

    public boolean isFullLocationList(String query) {
        // A transaction must read its own changes, including changes that may roll back.
        return (query == null || query.isBlank()) && !TransactionSynchronizationManager.isActualTransactionActive();
    }
}
