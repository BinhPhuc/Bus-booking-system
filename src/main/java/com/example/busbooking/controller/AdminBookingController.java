package com.example.busbooking.controller;

import com.example.busbooking.dto.booking.response.BookingResponse;
import com.example.busbooking.dto.common.PageResponse;
import com.example.busbooking.enums.BookingStatus;
import com.example.busbooking.service.BookingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/bookings")
@SecurityRequirement(name = "bearerAuth")
public class AdminBookingController {
    private final BookingService service;

    public AdminBookingController(BookingService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "List bookings across all users with optional filters")
    public PageResponse<BookingResponse> list(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) Long tripId,
            @RequestParam(required = false) BookingStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return PageResponse.from(service.listForAdmin(userId, tripId, status, PageResponse.request(page, limit))
                .map(BookingResponse::from));
    }
}
