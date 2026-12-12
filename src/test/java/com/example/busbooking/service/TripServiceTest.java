package com.example.busbooking.service;

import com.example.busbooking.cache.TripSearchCache;
import com.example.busbooking.dto.common.PageResponse;
import com.example.busbooking.dto.trip.response.TripResponse;
import com.example.busbooking.entity.LocationEntity;
import com.example.busbooking.entity.OperatorEntity;
import com.example.busbooking.entity.RouteEntity;
import com.example.busbooking.entity.TripEntity;
import com.example.busbooking.entity.VehicleEntity;
import com.example.busbooking.enums.OperatorStatus;
import com.example.busbooking.enums.RouteStatus;
import com.example.busbooking.enums.TripStatus;
import com.example.busbooking.enums.VehicleStatus;
import com.example.busbooking.exception.ResourceNotFoundException;
import com.example.busbooking.repository.BookingRepository;
import com.example.busbooking.repository.RouteRepository;
import com.example.busbooking.repository.TripRepository;
import com.example.busbooking.repository.VehicleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class TripServiceTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-10-24T20:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate DATE = LocalDate.of(2026, 10, 25);
    private static final LocalDateTime NOW = DATE.atTime(3, 0);
    private static final PageRequest PAGE = PageRequest.of(1, 10);

    private final TripRepository trips = mock(TripRepository.class);
    private final TripSearchCache cache = mock(TripSearchCache.class);
    private final TripService service = new TripService(trips, mock(RouteRepository.class),
            mock(VehicleRepository.class), mock(BookingRepository.class), cache, CLOCK);

    private TripEntity trip() {
        var route = new RouteEntity(new LocationEntity("Origin", "A", "Address"),
                new LocationEntity("Destination", "B", "Address"), 120, RouteStatus.ACTIVE);
        var operator = new OperatorEntity("Operator", "Address", "0901234567",
                "operator@example.com", OperatorStatus.ACTIVE);
        var vehicle = new VehicleEntity(operator, "51A12345", "SLEEPER", 30, VehicleStatus.ACTIVE);
        var trip = new TripEntity();
        trip.updateDetails(route, vehicle, DATE.atTime(8, 0), DATE.atTime(10, 0),
                BigDecimal.TEN, 23, TripStatus.SCHEDULED);
        return trip;
    }

    private void cacheMiss() {
        when(cache.get(any(), any(), any(), eq(PAGE), any())).thenAnswer(call -> {
            Supplier<PageResponse<TripResponse>> load = call.getArgument(4);
            return load.get();
        });
    }

    @Test
    void searchMapsTripDetailsAndPageTotals() {
        cacheMiss();
        when(trips.search(1L, 2L, DATE.atStartOfDay(), DATE.plusDays(1).atStartOfDay(), NOW, PAGE))
                .thenReturn(new PageImpl<>(List.of(trip()), PAGE, 11));

        var result = service.searchTrips(1L, 2L, DATE, PAGE);

        assertThat(result.page()).isEqualTo(1);
        assertThat(result.totalElements()).isEqualTo(11);
        assertThat(result.totalPages()).isEqualTo(2);
        assertThat(result.content()).singleElement().satisfies(item -> {
            assertThat(item.route().origin()).isEqualTo("Origin");
            assertThat(item.vehicle().operatorName()).isEqualTo("Operator");
            assertThat(item.availableSeats()).isEqualTo(23);
        });
    }

    @Test
    void searchUsesVietnamTimeAndHalfOpenWholeDayRange() {
        cacheMiss();
        when(trips.search(1L, 2L, DATE.atStartOfDay(), DATE.plusDays(1).atStartOfDay(), NOW, PAGE))
                .thenReturn(Page.empty(PAGE));
        assertThat(service.searchTrips(1L, 2L, DATE, PAGE).content()).isEmpty();
        verify(trips).search(1L, 2L, DATE.atStartOfDay(), DATE.plusDays(1).atStartOfDay(), NOW, PAGE);
    }

    @Test
    void searchWithoutDatePassesBothBoundsAsNull() {
        cacheMiss();
        when(trips.search(null, 2L, null, null, NOW, PAGE)).thenReturn(Page.empty(PAGE));
        assertThat(service.searchTrips(null, 2L, null, PAGE).content()).isEmpty();
        verify(trips).search(null, 2L, null, null, NOW, PAGE);
    }

    @Test
    void searchAllowsAllFiltersToBeOmitted() {
        cacheMiss();
        when(trips.search(null, null, null, null, NOW, PAGE)).thenReturn(Page.empty(PAGE));
        assertThat(service.searchTrips(null, null, null, PAGE).content()).isEmpty();
        verify(trips).search(null, null, null, null, NOW, PAGE);
    }

    @Test
    void cachedPageSkipsDatabaseLookup() {
        var cached = new PageResponse<TripResponse>(List.of(), 1, 10, 0, 0);
        when(cache.get(eq(1L), eq(2L), eq(DATE), eq(PAGE), any())).thenReturn(cached);
        assertThat(service.searchTrips(1L, 2L, DATE, PAGE)).isSameAs(cached);
        verifyNoInteractions(trips);
    }

    @Test
    void getTripByIdLoadsDetailsWithoutSearchCache() {
        var trip = trip();
        when(trips.findDetailedById(10L)).thenReturn(Optional.of(trip));
        assertThat(service.getTripById(10L)).isEqualTo(TripResponse.from(trip));
        verifyNoInteractions(cache);
    }

    @Test
    void getMissingTripReturnsNotFound() {
        assertThatThrownBy(() -> service.getTripById(99L))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage("Trip not found with id: 99");
    }
}
