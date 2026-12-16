package com.example.busbooking.exception.handler;

import com.example.busbooking.exception.AccountNotEligibleException;
import com.example.busbooking.exception.BookingCapacityExceededException;
import com.example.busbooking.exception.BusinessException;
import com.example.busbooking.exception.DuplicateEmailException;
import com.example.busbooking.exception.DuplicateLocationException;
import com.example.busbooking.exception.DuplicateOperatorException;
import com.example.busbooking.exception.DuplicateRouteException;
import com.example.busbooking.exception.DuplicateVehicleException;
import com.example.busbooking.exception.ForbiddenOperationException;
import com.example.busbooking.exception.IdempotencyKeyConflictException;
import com.example.busbooking.exception.InactiveOperatorException;
import com.example.busbooking.exception.InsufficientSeatsException;
import com.example.busbooking.exception.InvalidAuthInputException;
import com.example.busbooking.exception.InvalidCredentialsException;
import com.example.busbooking.exception.InvalidOperatorInputException;
import com.example.busbooking.exception.InvalidVerificationCodeException;
import com.example.busbooking.exception.LocationInUseException;
import com.example.busbooking.exception.OperatorInUseException;
import com.example.busbooking.exception.ResourceNotFoundException;
import com.example.busbooking.exception.RouteEndpointsLockedException;
import com.example.busbooking.exception.RouteInUseException;
import com.example.busbooking.exception.TripConflictException;
import com.example.busbooking.exception.VehicleIdentityLockedException;
import com.example.busbooking.exception.VehicleInUseException;
import com.example.busbooking.exception.VerificationRateLimitException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.http.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.request.*;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import java.util.*;

@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    private final ApiErrorWriter apiErrorWriter;

    @ExceptionHandler(InvalidAuthInputException.class)
    public ResponseEntity<Object> invalidInput(InvalidAuthInputException error, WebRequest request) {
        return reply(request, 400, "VALIDATION_ERROR", "Request validation failed", Map.of(error.getField(), error.getMessage()), new HttpHeaders());
    }

    @ExceptionHandler(DuplicateEmailException.class)
    public ResponseEntity<Object> duplicate(WebRequest request) {
        return reply(request, 409, "EMAIL_ALREADY_EXISTS", "Email is already registered", Map.of(), new HttpHeaders());
    }

    @ExceptionHandler(DuplicateLocationException.class)
    public ResponseEntity<Object> duplicateLocation(WebRequest request) {
        return reply(request, 409, "LOCATION_ALREADY_EXISTS", "Location already exists", Map.of(), new HttpHeaders());
    }

    @ExceptionHandler(LocationInUseException.class)
    public ResponseEntity<Object> locationInUse(LocationInUseException error, WebRequest request) {
        return reply(request, 409, "LOCATION_IN_USE", error.getMessage(), Map.of(), new HttpHeaders());
    }

    @ExceptionHandler(DuplicateOperatorException.class)
    public ResponseEntity<Object> duplicateOperator(WebRequest request) {
        return reply(request, 409, "OPERATOR_ALREADY_EXISTS", "Operator name or email already exists", Map.of(), new HttpHeaders());
    }

    @ExceptionHandler(OperatorInUseException.class)
    public ResponseEntity<Object> operatorInUse(WebRequest request) {
        return reply(request, 409, "OPERATOR_IN_USE", "Operator still has operational vehicles or trips", Map.of(), new HttpHeaders());
    }

    @ExceptionHandler(DuplicateRouteException.class)
    public ResponseEntity<Object> duplicateRoute(WebRequest request) {
        return reply(request, 409, "ROUTE_ALREADY_EXISTS", "Route already exists", Map.of(), new HttpHeaders());
    }

    @ExceptionHandler(RouteEndpointsLockedException.class)
    public ResponseEntity<Object> routeEndpointsLocked(WebRequest request) {
        return reply(request, 409, "ROUTE_ENDPOINTS_LOCKED",
                "Route endpoints cannot be changed after the route has trips", Map.of(), new HttpHeaders());
    }

    @ExceptionHandler(RouteInUseException.class)
    public ResponseEntity<Object> routeInUse(WebRequest request) {
        return reply(request, 409, "ROUTE_IN_USE", "Route still has scheduled or in-progress trips", Map.of(), new HttpHeaders());
    }

    @ExceptionHandler(DuplicateVehicleException.class)
    public ResponseEntity<Object> duplicateVehicle(WebRequest request) {
        return reply(request, 409, "VEHICLE_ALREADY_EXISTS", "Vehicle license plate already exists", Map.of(), new HttpHeaders());
    }

    @ExceptionHandler(VehicleIdentityLockedException.class)
    public ResponseEntity<Object> vehicleIdentityLocked(WebRequest request) {
        return reply(request, 409, "VEHICLE_IDENTITY_LOCKED",
                "Vehicle identity cannot be changed after the vehicle has trips", Map.of(), new HttpHeaders());
    }

    @ExceptionHandler(VehicleInUseException.class)
    public ResponseEntity<Object> vehicleInUse(WebRequest request) {
        return reply(request, 409, "VEHICLE_IN_USE", "Vehicle still has scheduled or in-progress trips", Map.of(), new HttpHeaders());
    }

    @ExceptionHandler(InactiveOperatorException.class)
    public ResponseEntity<Object> inactiveOperator(WebRequest request) {
        return reply(request, 409, "OPERATOR_INACTIVE", "Operator must be active for this vehicle state", Map.of(), new HttpHeaders());
    }

    @ExceptionHandler(InvalidOperatorInputException.class)
    public ResponseEntity<Object> invalidOperatorInput(InvalidOperatorInputException error, WebRequest request) {
        return reply(request, 400, "VALIDATION_ERROR", "Request validation failed",
                Map.of(error.getField(), error.getMessage()), new HttpHeaders());
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<Object> unauthorized(WebRequest request) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        return reply(request, 401, "UNAUTHORIZED", "Authentication is required", Map.of(), headers);
    }

    @ExceptionHandler(InvalidVerificationCodeException.class)
    public ResponseEntity<Object> invalidCode(WebRequest request) {
        return reply(request, 400, "INVALID_VERIFICATION_CODE", "Verification code is invalid or expired", Map.of(), new HttpHeaders());
    }

    @ExceptionHandler(VerificationRateLimitException.class)
    public ResponseEntity<Object> cooldown(WebRequest request) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.RETRY_AFTER, "60");
        return reply(request, 429, "RATE_LIMITED", "Please wait before requesting another code", Map.of(), headers);
    }

    @ExceptionHandler(ForbiddenOperationException.class)
    public ResponseEntity<Object> forbidden(WebRequest request) {
        return reply(request, 403, "FORBIDDEN", "You do not have permission to perform this operation", Map.of(), new HttpHeaders());
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<Object> notFound(ResourceNotFoundException error, WebRequest request) {
        return reply(request, 404, "NOT_FOUND", error.getMessage(), Map.of(), new HttpHeaders());
    }

    @ExceptionHandler(AccountNotEligibleException.class)
    public ResponseEntity<Object> ineligible(WebRequest request) {
        return reply(request, 409, "ACCOUNT_NOT_ELIGIBLE", "Target account must be active and email-verified before promotion", Map.of(), new HttpHeaders());
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Object> business(BusinessException error, WebRequest request) {
        return reply(request, 400, "BUSINESS_ERROR", "Request cannot be processed", Map.of(), new HttpHeaders());
    }

    @ExceptionHandler(TripConflictException.class)
    public ResponseEntity<Object> tripConflict(TripConflictException error, WebRequest request) {
        return reply(request, 409, "TRIP_CONFLICT", error.getMessage(), Map.of(), new HttpHeaders());
    }

    @ExceptionHandler(InsufficientSeatsException.class)
    public ResponseEntity<Object> insufficientSeats(InsufficientSeatsException error, WebRequest request) {
        return reply(request, 409, "INSUFFICIENT_SEATS", error.getMessage(), Map.of(), new HttpHeaders());
    }

    @ExceptionHandler(IdempotencyKeyConflictException.class)
    public ResponseEntity<Object> idempotencyKeyConflict(IdempotencyKeyConflictException error, WebRequest request) {
        return reply(request, 409, "IDEMPOTENCY_KEY_CONFLICT", error.getMessage(), Map.of(), new HttpHeaders());
    }

    @ExceptionHandler(BookingCapacityExceededException.class)
    public ResponseEntity<Object> bookingCapacityExceeded(WebRequest request) {
        return busy(request, "BOOKING_BUSY", "Too many bookings are being processed; try again shortly");
    }

    // The row lock was not acquired within lock_timeout (or the transaction was a deadlock victim).
    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<Object> lockTimeout(WebRequest request) {
        return busy(request, "RESOURCE_BUSY", "The resource is busy; try again shortly");
    }

    // No database connection became free within the pool's connection timeout.
    @ExceptionHandler({CannotCreateTransactionException.class, DataAccessResourceFailureException.class})
    public ResponseEntity<Object> databaseBusy(WebRequest request) {
        return busy(request, "DATABASE_BUSY", "The service is busy; try again shortly");
    }

    private ResponseEntity<Object> busy(WebRequest request, String code, String message) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.RETRY_AFTER, "1");
        return reply(request, 503, code, message, Map.of(), headers);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> unexpected(WebRequest request) {
        // Do not serialize SQL, credentials, rejected values or exception messages.
        return reply(request, 500, "INTERNAL_ERROR", "An internal error occurred", Map.of(), new HttpHeaders());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException error,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> details = new TreeMap<>();
        error.getBindingResult().getFieldErrors().forEach(field ->
                details.putIfAbsent(field.getField(), Objects.requireNonNullElse(field.getDefaultMessage(), "Invalid value")));
        return reply(request, 400, "VALIDATION_ERROR", "Request validation failed", details, headers);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception error, Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String code = switch (status.value()) {
            case 400 -> "INVALID_REQUEST";
            case 404 -> "NOT_FOUND";
            case 405 -> "METHOD_NOT_ALLOWED";
            case 415 -> "UNSUPPORTED_MEDIA_TYPE";
            default -> status.is5xxServerError() ? "INTERNAL_ERROR" : "INVALID_REQUEST";
        };
        String message = status.is5xxServerError() ? "An internal error occurred" : "Request cannot be processed";
        return reply(request, status.value(), code, message, Map.of(), headers);
    }

    private ResponseEntity<Object> reply(WebRequest request, int status, String code, String message,
                                          Map<String, String> details, HttpHeaders source) {
        HttpHeaders headers = new HttpHeaders();
        headers.putAll(source);
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setCacheControl(CacheControl.noStore());
        String path = ((ServletWebRequest) request).getRequest().getRequestURI();
        return new ResponseEntity<>(apiErrorWriter.body(path, status, code, message, details),
                headers, HttpStatusCode.valueOf(status));
    }
}
