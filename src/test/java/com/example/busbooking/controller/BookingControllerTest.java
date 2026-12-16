package com.example.busbooking.controller;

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
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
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

    private BookingResponse booking(Long id, BookingStatus status) {
        return new BookingResponse(id, "BK-" + id, 15L, "Nguyen Van A", "0901234567", 2,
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
        BookingRequest bookingRequest = new BookingRequest(15L, "Nguyen Van A", "0901234567", 2);
        BookingResponse bookingResponse = booking(100L, BookingStatus.CONFIRMED);
        Authentication authentication = authentication("7", "ROLE_USER");

        when(bookingService.create(7L, bookingRequest, null))
                .thenReturn(bookingResponse);

        ResponseEntity<BookingResponse> result = bookingController.create(bookingRequest, null, authentication);

        assertEquals(HttpStatus.CREATED, result.getStatusCode());
        assertEquals(bookingResponse, result.getBody());
        verify(bookingService).create(7L, bookingRequest, null);
    }

    @Test
    void get_asOwner_shouldReturnBooking() {
        BookingResponse expectedBookingResponse = booking(100L, BookingStatus.CONFIRMED);
        when(bookingService.get(7L, false, 100L)).thenReturn(expectedBookingResponse);

        BookingResponse actualBookingResponse = bookingController.get(100L, authentication("7", "ROLE_USER"));

        assertEquals(100L, actualBookingResponse.id());
        verify(bookingService).get(7L, false, 100L);
    }

    @Test
    void get_asAdmin_shouldPassAdminFlag() {
        BookingResponse bookingResponse = booking(100L, BookingStatus.CONFIRMED);
        when(bookingService.get(1L, true, 100L)).thenReturn(bookingResponse);

        bookingController.get(100L, authentication("1", "ROLE_ADMIN"));

        verify(bookingService).get(1L, true, 100L);
    }

    @Test
    void cancel_asOwner_shouldCallServiceAndReturnResponse() {
        BookingResponse cancelled = booking(100L, BookingStatus.CANCELLED);
        when(bookingService.cancel(7L, false, 100L)).thenReturn(cancelled);

        BookingResponse bookingResponse = bookingController.cancel(100L, authentication("7", "ROLE_USER"));

        assertEquals(100L, bookingResponse.id());
        assertEquals(BookingStatus.CANCELLED, bookingResponse.status());
        verify(bookingService).cancel(7L, false, 100L);
    }

    @Test
    void history_shouldReturnCurrentUsersBookings() {
        var booking1 = mock(BookingHistoryResponse.class);
        var booking2 = mock(BookingHistoryResponse.class);
        when(booking1.id()).thenReturn(101L);
        when(booking2.id()).thenReturn(102L);
        var pageable = PageRequest.of(0, 20);
        when(bookingService.history(7L, pageable)).thenReturn(new PageImpl<>(List.of(booking1, booking2)));

        var result = bookingController.history(0, 20, authentication("7", "ROLE_USER"));

        assertEquals(List.of(101L, 102L), result.content().stream().map(BookingHistoryResponse::id).toList());
        verify(bookingService).history(7L, pageable);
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
        Authentication authentication = mock(Authentication.class);
        when(authentication.isAuthenticated()).thenReturn(false);
        BookingRequest bookingRequest = mock(BookingRequest.class);

        ForbiddenOperationException exception = assertThrows(
                ForbiddenOperationException.class,
                () -> bookingController.create(bookingRequest, null, authentication)
        );

        assertEquals("Authentication is required", exception.getMessage());
        verifyNoInteractions(bookingService);
    }

    @Test
    void cancel_withNonNumericPrincipal_shouldThrowForbiddenOperationException() {
        Authentication authentication = authentication("not-a-number", "ROLE_USER");

        ForbiddenOperationException exception = assertThrows(
                ForbiddenOperationException.class,
                () -> bookingController.cancel(100L, authentication)
        );

        assertEquals("Authenticated principal must contain a numeric user id", exception.getMessage());
        verifyNoInteractions(bookingService);
    }
}
