package com.example.busbooking.service;

import com.example.busbooking.dto.booking.response.BookingResponse;
import com.example.busbooking.entity.BookingEntity;
import com.example.busbooking.enums.BookingStatus;
import com.example.busbooking.repository.BookingRepository;
import com.example.busbooking.repository.TripRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminBookingServiceTest {

    private static final PageRequest PAGE = PageRequest.of(1, 10);
    BookingRepository repository = mock(BookingRepository.class);
    BookingService service = new BookingService(repository, mock(TripRepository.class),
            new io.micrometer.core.instrument.simple.SimpleMeterRegistry());

    @Test void filtersAreDelegatedAndResultsAreNotRestrictedToCurrentUser() {
        BookingEntity booking = mock(BookingEntity.class);
        when(booking.getId()).thenReturn(42L);
        when(repository.findForAdmin(7L, 9L, BookingStatus.CONFIRMED, PAGE)).thenReturn(new PageImpl<>(List.of(booking), PAGE, 11));
        assertThat(service.listForAdmin(7L, 9L, BookingStatus.CONFIRMED, PAGE)).extracting(BookingResponse::id).containsExactly(42L);
        verify(repository).findForAdmin(7L, 9L, BookingStatus.CONFIRMED, PAGE);
    }

    @Test void noFiltersRequestsBookingsAcrossAllUsers() {
        when(repository.findForAdmin(null, null, null, PAGE)).thenReturn(Page.empty(PAGE));
        assertThat(service.listForAdmin(null, null, null, PAGE)).isEmpty();
        verify(repository).findForAdmin(null, null, null, PAGE);
    }
}
