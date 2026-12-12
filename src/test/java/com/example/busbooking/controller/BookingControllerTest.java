package com.example.busbooking.controller;

import com.example.busbooking.domain.model.Booking;
import com.example.busbooking.dto.booking.request.BookingRequest;
import com.example.busbooking.dto.booking.response.BookingHistoryResponse;
import com.example.busbooking.dto.booking.response.BookingResponse;
import com.example.busbooking.enums.BookingStatus;
import com.example.busbooking.exception.ForbiddenOperationException;
import com.example.busbooking.service.BookingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingControllerTest {

    @Mock
    private BookingService bookingService;

    @InjectMocks
    private BookingController bookingController;

    private Booking booking(Long id, BookingStatus status) {
        return new Booking(id, "BK-" + id, 7L, 15L, "Nguyen Van A", "0901234567", 2,
                BigDecimal.valueOf(100000), BigDecimal.valueOf(200000), status,
                LocalDateTime.of(2026, 12, 1, 8, 0));
    }

    private Authentication authentication(String userId, String... roles) {
        var authorities = java.util.Arrays.stream(roles)
                .map(SimpleGrantedAuthority::new)
                .toList();
        return new UsernamePasswordAuthenticationToken(userId, null, authorities);
    }

    @Test
    void create_withAuthenticatedUser_shouldReturn201() {
        BookingRequest request = new BookingRequest(15L, "Nguyen Van A", "0901234567", 2);
        Booking booking = booking(100L, BookingStatus.CONFIRMED);
        Authentication auth = authentication("7", "ROLE_USER");

        when(bookingService.create(7L, 15L, "Nguyen Van A", "0901234567", 2))
                .thenReturn(booking);

        ResponseEntity<BookingResponse> result = bookingController.create(request, auth);

        assertEquals(HttpStatus.CREATED, result.getStatusCode());
        assertEquals(new BookingResponse(100L, "BK-100", 15L, "Nguyen Van A", "0901234567", 2,
                booking.getUnitPrice(), booking.getTotalAmount(), BookingStatus.CONFIRMED, booking.getBookedAt()),
                result.getBody());
        verify(bookingService).create(7L, 15L, "Nguyen Van A", "0901234567", 2);
    }

    @Test
    void get_asOwner_shouldReturnBooking() {
        Booking booking = booking(100L, BookingStatus.CONFIRMED);
        when(bookingService.get(7L, false, 100L)).thenReturn(booking);

        BookingResponse result = bookingController.get(100L, authentication("7", "ROLE_USER"));

        assertEquals(100L, result.id());
        verify(bookingService).get(7L, false, 100L);
    }

    @Test
    void get_asAdmin_shouldPassAdminFlag() {
        Booking booking = booking(100L, BookingStatus.CONFIRMED);
        when(bookingService.get(1L, true, 100L)).thenReturn(booking);

        bookingController.get(100L, authentication("1", "ROLE_ADMIN"));

        verify(bookingService).get(1L, true, 100L);
    }

    @Test
    void cancel_asOwner_shouldCallServiceAndReturnResponse() {
        Booking cancelled = booking(100L, BookingStatus.CANCELLED);
        when(bookingService.cancel(7L, false, 100L)).thenReturn(cancelled);

        BookingResponse result = bookingController.cancel(100L, authentication("7", "ROLE_USER"));

        assertEquals(100L, result.id());
        assertEquals(BookingStatus.CANCELLED, result.status());
        verify(bookingService).cancel(7L, false, 100L);
    }

    @Test
    void history_shouldReturnCurrentUsersBookings() {
        Booking booking1 = booking(101L, BookingStatus.CONFIRMED);
        Booking booking2 = booking(102L, BookingStatus.CANCELLED);
        when(bookingService.history(7L)).thenReturn(List.of(booking1, booking2));

        List<BookingHistoryResponse> result = bookingController.history(authentication("7", "ROLE_USER"));

        assertEquals(List.of(101L, 102L), result.stream().map(BookingHistoryResponse::id).toList());
        verify(bookingService).history(7L);
    }

    @Test
    void get_withoutAuthentication_shouldThrowForbiddenOperationException() {
        ForbiddenOperationException exception = assertThrows(
                ForbiddenOperationException.class,
                () -> bookingController.get(100L, null)
        );

        assertEquals("Authentication is required", exception.getMessage());
        verifyNoInteractions(bookingService);
    }

    @Test
    void create_withUnauthenticatedPrincipal_shouldThrowForbiddenOperationException() {
        Authentication auth = mock(Authentication.class);
        when(auth.isAuthenticated()).thenReturn(false);
        BookingRequest request = mock(BookingRequest.class);

        ForbiddenOperationException exception = assertThrows(
                ForbiddenOperationException.class,
                () -> bookingController.create(request, auth)
        );

        assertEquals("Authentication is required", exception.getMessage());
        verifyNoInteractions(bookingService);
    }

    @Test
    void cancel_withNonNumericPrincipal_shouldThrowForbiddenOperationException() {
        Authentication auth = authentication("not-a-number", "ROLE_USER");

        ForbiddenOperationException exception = assertThrows(
                ForbiddenOperationException.class,
                () -> bookingController.cancel(100L, auth)
        );

        assertEquals("Authenticated principal must contain a numeric user id", exception.getMessage());
        verifyNoInteractions(bookingService);
    }
}
