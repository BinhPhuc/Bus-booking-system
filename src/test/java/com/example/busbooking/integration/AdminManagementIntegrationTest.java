package com.example.busbooking.integration;

import com.example.busbooking.dto.booking.request.BookingRequest;
import com.example.busbooking.dto.trip.request.TripRequest;
import com.example.busbooking.exception.BusinessException;
import com.example.busbooking.exception.InsufficientSeatsException;
import com.example.busbooking.exception.TripConflictException;
import com.example.busbooking.security.JwtService;
import com.example.busbooking.service.BookingService;
import com.example.busbooking.service.TripService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminManagementIntegrationTest {
    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired JwtService jwtService;
    @Autowired ObjectMapper objectMapper;
    @Autowired BookingService bookingService;
    @Autowired TripService tripService;
    @Autowired PlatformTransactionManager platformTransactionManager;
    @Autowired jakarta.persistence.EntityManager entityManager;
    Long user, otherUser, admin, superAdmin, origin, destination, route, operator, vehicle;
    String suffix;

    @BeforeEach void seed() {
        assertThat(jdbcTemplate.queryForObject("SELECT current_database()", String.class)).isEqualTo("busbooking_test");
        suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        user = insertUser("USER", "user");
        otherUser = insertUser("USER", "other");
        admin = insertUser("ADMIN", "admin");
        superAdmin = insertUser("SUPER_ADMIN", "super");
        origin = jdbcTemplate.queryForObject("INSERT INTO locations(name,province,address) VALUES (?, 'Test', 'Test') RETURNING id", Long.class, "Origin " + suffix);
        destination = jdbcTemplate.queryForObject("INSERT INTO locations(name,province,address) VALUES (?, 'Test', 'Test') RETURNING id", Long.class, "Destination " + suffix);
        route = jdbcTemplate.queryForObject("INSERT INTO routes(origin_id,destination_id,estimated_duration_minutes,status) VALUES (?, ?, 120, 'ACTIVE') RETURNING id", Long.class, origin, destination);
        operator = jdbcTemplate.queryForObject("INSERT INTO bus_operators(name,address,phone,email,status) VALUES (?, 'Test', '0901234567', ?, 'ACTIVE') RETURNING id", Long.class, "Operator " + suffix, suffix + "@operator.test");
        vehicle = insertVehicle(10);
    }

    @AfterEach void cleanup() {
        jdbcTemplate.update("DELETE FROM bookings WHERE trip_id IN (SELECT id FROM trips WHERE route_id = ?)", route);
        jdbcTemplate.update("DELETE FROM trips WHERE route_id = ?", route);
        jdbcTemplate.update("DELETE FROM vehicles WHERE operator_id = ?", operator);
        jdbcTemplate.update("DELETE FROM bus_operators WHERE id = ?", operator);
        jdbcTemplate.update("DELETE FROM routes WHERE id = ?", route);
        jdbcTemplate.update("DELETE FROM locations WHERE id IN (?, ?)", origin, destination);
        jdbcTemplate.update("DELETE FROM users WHERE id IN (?, ?, ?, ?)", user, otherUser, admin, superAdmin);
    }

    Long insertUser(String role, String name) {
        return jdbcTemplate.queryForObject("""
            INSERT INTO users(full_name,email,password,phone,role_id,status,email_verified)
            VALUES ('Test', ?, 'test-hash', '0901234567', (SELECT id FROM roles WHERE name = ?), 'ACTIVE', true) RETURNING id
            """, Long.class, name + suffix + "@admin-test.test", role);
    }

    Long insertVehicle(int capacity) {
        return jdbcTemplate.queryForObject("""
            INSERT INTO vehicles(operator_id,license_plate,vehicle_type,seat_capacity,status)
            VALUES (?, ?, 'SLEEPER', ?, 'ACTIVE') RETURNING id
            """, Long.class, operator, UUID.randomUUID().toString().substring(0, 18).toUpperCase(), capacity);
    }

    String token(Long id) { return "Bearer " + jwtService.issue(id).value(); }

    String body(Long vehicleId) {
        return """
            {"routeId":%d,"vehicleId":%d,"departureTime":"2026-11-10T08:00:00",
             "arrivalTime":"2026-11-10T10:00:00","price":150000}
            """.formatted(route, vehicleId);
    }

    Long createTrip() throws Exception {
        String result = mockMvc.perform(post("/api/admin/trips").header("Authorization", token(admin))
                .contentType(APPLICATION_JSON).content(body(vehicle))).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(result).get("id").asLong();
    }

    @Test void createPersistsCapacityStatusAndDetailedResponse() throws Exception {
        Long id = createTrip();
        assertThat(jdbcTemplate.queryForObject("SELECT available_seats FROM trips WHERE id = ?", Integer.class, id))
                .isEqualTo(10);
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM trips WHERE id = ?", String.class, id))
                .isEqualTo("SCHEDULED");
        mockMvc.perform(get("/api/admin/trips").header("Authorization", token(superAdmin)).param("routeId", route.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(id))
                .andExpect(jsonPath("$.content[0].route.origin").value("Origin " + suffix))
                .andExpect(jsonPath("$.content[0].vehicle.seatCapacity").value(10));
    }

    @Test void listIncludesAllStatesAndCombinesOptionalFilters() throws Exception {
        Long id = createTrip();
        jdbcTemplate.update("UPDATE trips SET status = 'COMPLETED' WHERE id = ?", id);
        createTrip();
        mockMvc.perform(get("/api/admin/trips").header("Authorization", token(admin)).param("routeId", route.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(2));
        mockMvc.perform(get("/api/admin/trips").header("Authorization", token(admin)).param("routeId", route.toString())
                .param("status", "COMPLETED").param("departureDate", "2026-11-10"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1)).andExpect(jsonPath("$.content[0].id").value(id));
        mockMvc.perform(get("/api/admin/trips").header("Authorization", token(admin)).param("routeId", route.toString())
                .param("departureDate", "2026-11-11")).andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(0));
        mockMvc.perform(get("/api/admin/trips").header("Authorization", token(admin)))
                .andExpect(status().isOk());
    }

    @Test void readAndCreateRequireAdminRoleAndValidJwt() throws Exception {
        for (var request : List.of(get("/api/admin/trips"), post("/api/admin/trips").contentType(APPLICATION_JSON).content(body(vehicle)))) {
            mockMvc.perform(request).andExpect(status().isUnauthorized());
            mockMvc.perform(request.header("Authorization", token(user))).andExpect(status().isForbidden());
        }
        mockMvc.perform(get("/api/admin/trips").header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/trips").header("Authorization", token(superAdmin))
                .contentType(APPLICATION_JSON).content(body(vehicle))).andExpect(status().isCreated());
    }

    @Test void invalidCreateAndFiltersAre400AndMissingReferencesAre404() throws Exception {
        for (String invalid : List.of("{}", body(vehicle).replace("150000", "-1"),
                body(vehicle).replace("150000", "1.001"), body(vehicle).replace("10:00:00", "08:00:00"),
                body(vehicle).replace("150000", "10000000000"))) {
            mockMvc.perform(post("/api/admin/trips").header("Authorization", token(admin))
                    .contentType(APPLICATION_JSON).content(invalid)).andExpect(status().isBadRequest());
        }
        mockMvc.perform(post("/api/admin/trips").header("Authorization", token(admin))
                .contentType(APPLICATION_JSON).content(body(999999999L))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/admin/trips").header("Authorization", token(admin)).param("status", "INVALID"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/trips").header("Authorization", token(admin)).param("departureDate", "2026-02-30"))
                .andExpect(status().isBadRequest());
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM trips WHERE route_id = ?", Integer.class, route)).isZero();
    }

    @Test void createCannotSetSeatCountOrStatusAndAcceptsZeroPrice() throws Exception {
        mockMvc.perform(post("/api/admin/trips").header("Authorization", token(admin)).contentType(APPLICATION_JSON)
                .content(body(vehicle).replace("150000", "0").replace("}", ",\"availableSeats\":999,\"status\":\"COMPLETED\"}")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/admin/trips").header("Authorization", token(admin)).contentType(APPLICATION_JSON)
                .content(body(vehicle).replace("150000", "0"))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.availableSeats").value(10)).andExpect(jsonPath("$.status").value("SCHEDULED"));
    }

    @Test void updateRouteReturnsAndPersistsBothNewEndpoints() throws Exception {
        Long id = createTrip();
        Long reverse = jdbcTemplate.queryForObject("""
                INSERT INTO routes(origin_id,destination_id,estimated_duration_minutes,status)
                VALUES (?, ?, 90, 'ACTIVE') RETURNING id
                """, Long.class, destination, origin);
        try {
            var previous = request(vehicle);
            var changed = new TripRequest(reverse, vehicle, previous.departureTime(),
                    previous.arrivalTime(), previous.price());
            mockMvc.perform(put("/api/admin/trips/" + id).header("Authorization", token(admin))
                            .contentType(APPLICATION_JSON).content(objectMapper.writeValueAsString(changed)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.routeId").value(reverse))
                    .andExpect(jsonPath("$.route.origin").value("Destination " + suffix))
                    .andExpect(jsonPath("$.destination").value("Origin " + suffix));
            assertThat(jdbcTemplate.queryForObject("SELECT route_id FROM trips WHERE id = ?", Long.class, id))
                    .isEqualTo(reverse);
        } finally {
            jdbcTemplate.update("DELETE FROM trips WHERE route_id = ?", reverse);
            jdbcTemplate.update("DELETE FROM routes WHERE id = ?", reverse);
        }
    }

    @Test void updateVehicleKeepsConfirmedSeatsAndReturnsFreshVehicleMapping() throws Exception {
        Long id = createTrip();
        var confirmed = bookingService.create(user, new BookingRequest(id, "Passenger", "0901234567", 3), null);
        var cancelled = bookingService.create(otherUser, new BookingRequest(id, "Other", "0901234567", 2), null);
        bookingService.cancel(otherUser, false, cancelled.id());
        Long replacement = insertVehicle(5);
        mockMvc.perform(put("/api/admin/trips/" + id).header("Authorization", token(superAdmin))
                .contentType(APPLICATION_JSON).content(body(replacement).replace("150000", "200000")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.availableSeats").value(2))
                .andExpect(jsonPath("$.vehicleId").value(replacement))
                .andExpect(jsonPath("$.vehicle.seatCapacity").value(5));
        assertThat(jdbcTemplate.queryForObject("SELECT vehicle_id FROM trips WHERE id = ?", Long.class, id))
                .isEqualTo(replacement);
        assertThat(jdbcTemplate.queryForObject("SELECT available_seats FROM trips WHERE id = ?", Integer.class, id))
                .isEqualTo(2);
        assertThat(bookingService.get(user, false, confirmed.id()).unitPrice()).isEqualByComparingTo("150000");
        bookingService.cancel(user, false, confirmed.id());
        assertThat(jdbcTemplate.queryForObject("SELECT available_seats FROM trips WHERE id = ?", Integer.class, id))
                .isEqualTo(5);
    }

    @Test void updatingSameVehiclePreservesReservedSeatsAndBookingPrices() throws Exception {
        Long id = createTrip();
        bookingService.create(user, new BookingRequest(id, "Passenger", "0901234567", 4), null);
        mockMvc.perform(put("/api/admin/trips/" + id).header("Authorization", token(admin))
                .contentType(APPLICATION_JSON).content(body(vehicle).replace("150000", "200000")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.availableSeats").value(6));
        assertThat(jdbcTemplate.queryForObject("SELECT available_seats FROM trips WHERE id = ?", Integer.class, id))
                .isEqualTo(6);
    }

    @Test void insufficientCapacityRollsBackTripAndPreservesBooking() throws Exception {
        Long id = createTrip();
        var bookingResponse = bookingService.create(user, new BookingRequest(id, "Passenger", "0901234567", 4), null);
        Long replacement = insertVehicle(3);
        mockMvc.perform(put("/api/admin/trips/" + id).header("Authorization", token(admin))
                .contentType(APPLICATION_JSON).content(body(replacement).replace("150000", "200000")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("TRIP_CONFLICT"));
        assertThat(jdbcTemplate.queryForObject("SELECT vehicle_id FROM trips WHERE id = ?", Long.class, id))
                .isEqualTo(vehicle);
        assertThat(jdbcTemplate.queryForObject("SELECT available_seats FROM trips WHERE id = ?", Integer.class, id))
                .isEqualTo(6);
        assertThat(jdbcTemplate.queryForObject("SELECT price FROM trips WHERE id = ?", java.math.BigDecimal.class, id)).isEqualByComparingTo("150000");
        assertThat(bookingService.get(user, false, bookingResponse.id()).status().name()).isEqualTo("CONFIRMED");
    }

    @Test void updateChecksAuthMissingInvalidReferencesAndTripState() throws Exception {
        Long id = createTrip();
        mockMvc.perform(put("/api/admin/trips/" + id).contentType(APPLICATION_JSON).content(body(vehicle)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/admin/trips/" + id).header("Authorization", token(user))
                .contentType(APPLICATION_JSON).content(body(vehicle))).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/admin/trips/999999999").header("Authorization", token(admin))
                .contentType(APPLICATION_JSON).content(body(vehicle))).andExpect(status().isNotFound());
        mockMvc.perform(put("/api/admin/trips/" + id).header("Authorization", token(admin))
                .contentType(APPLICATION_JSON).content(body(999999999L))).andExpect(status().isNotFound());
        mockMvc.perform(put("/api/admin/trips/" + id).header("Authorization", token(admin))
                .contentType(APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
        for (String state : List.of("IN_PROGRESS", "COMPLETED", "CANCELLED")) {
            jdbcTemplate.update("UPDATE trips SET status = ? WHERE id = ?", state, id);
            mockMvc.perform(put("/api/admin/trips/" + id).header("Authorization", token(admin))
                    .contentType(APPLICATION_JSON).content(body(vehicle))).andExpect(status().isConflict());
        }
    }

    TripRequest request(Long vehicleId) {
        return new TripRequest(route, vehicleId, LocalDateTime.of(2026, 11, 10, 8, 0),
                LocalDateTime.of(2026, 11, 10, 10, 0), new BigDecimal("150000"));
    }

    // Hold a real transaction open, then observe the competing PostgreSQL connection waiting on
    // its row lock before allowing commit. No sleep-based assumptions about thread scheduling.
    Throwable compete(Runnable holder, Supplier<?> contender) throws Exception {
        var held = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        String applicationName = "admin-race-" + suffix;
        ExecutorService executorService = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = executorService.submit(() -> new TransactionTemplate(platformTransactionManager).executeWithoutResult(tx -> {
                holder.run();
                held.countDown();
                try {
                    if (!release.await(15, TimeUnit.SECONDS)) throw new AssertionError("Holder timed out");
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(error);
                }
            }));
            assertThat(held.await(10, TimeUnit.SECONDS)).as("Holder acquired lock").isTrue();
            Future<Throwable> second = executorService.submit(() -> {
                try {
                    new TransactionTemplate(platformTransactionManager).execute(tx -> {
                        jdbcTemplate.queryForObject("SELECT set_config('application_name', ?, true)", String.class, applicationName);
                        return contender.get();
                    });
                    return null;
                } catch (RuntimeException error) {
                    return error;
                }
            });
            boolean waiting = false;
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (System.nanoTime() < deadline && !second.isDone()) {
                waiting = Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                    SELECT EXISTS (SELECT 1 FROM pg_stat_activity
                    WHERE application_name = ? AND wait_event_type = 'Lock')
                    """, Boolean.class, applicationName));
                if (waiting) break;
                Thread.onSpinWait();
            }
            assertThat(waiting).as("Contender waits on the database lock").isTrue();
            release.countDown();
            first.get(10, TimeUnit.SECONDS);
            return second.get(10, TimeUnit.SECONDS);
        } finally {
            release.countDown();
            executorService.shutdownNow();
            assertThat(executorService.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    void assertSeatInvariant(Long tripId, int capacity, int confirmedSeats) {
        assertThat(jdbcTemplate.queryForObject("SELECT available_seats FROM trips WHERE id = ?", Integer.class, tripId))
                .isEqualTo(capacity - confirmedSeats);
        assertThat(jdbcTemplate.queryForObject("SELECT COALESCE(SUM(quantity), 0) FROM bookings WHERE trip_id = ? AND status = 'CONFIRMED'", Long.class, tripId))
                .isEqualTo(confirmedSeats);
    }

    @Test @Tag("concurrency") void bookingWaitsForVehicleChangeAndCannotOversellNewCapacity() throws Exception {
        Long id = createTrip();
        bookingService.create(user, new BookingRequest(id, "First", "0901234567", 3), null);
        Long replacement = insertVehicle(5);
        Throwable failure = compete(() -> tripService.update(id, request(replacement)),
                () -> bookingService.create(otherUser, new BookingRequest(id, "Other", "0901234567", 3), null));
        assertThat(failure).isInstanceOf(InsufficientSeatsException.class);
        assertThat(jdbcTemplate.queryForObject("SELECT vehicle_id FROM trips WHERE id = ?", Long.class, id))
                .isEqualTo(replacement);
        assertSeatInvariant(id, 5, 3);
    }

    @Test @Tag("concurrency") void vehicleChangeWaitsForBookingThenRejectsInsufficientCapacity() throws Exception {
        Long id = createTrip();
        Long replacement = insertVehicle(3);
        Throwable failure = compete(() -> bookingService.create(user, new BookingRequest(id, "First", "0901234567", 4), null),
                () -> tripService.update(id, request(replacement)));
        assertThat(failure).isInstanceOf(TripConflictException.class);
        assertThat(jdbcTemplate.queryForObject("SELECT vehicle_id FROM trips WHERE id = ?", Long.class, id))
                .isEqualTo(vehicle);
        assertSeatInvariant(id, 10, 4);
    }

    @Test void softCancelIsIdempotentAndKeepsCancelledBookingHistory() throws Exception {
        Long id = createTrip();
        var cancelledBooking = bookingService.create(user, new BookingRequest(id, "Passenger", "0901234567", 2), null);
        bookingService.cancel(user, false, cancelledBooking.id());
        for (Long actor : List.of(admin, superAdmin)) {
            mockMvc.perform(delete("/api/admin/trips/" + id).header("Authorization", token(actor)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id))
                    .andExpect(jsonPath("$.status").value("CANCELLED"));
        }
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM trips WHERE id = ?", Integer.class, id))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, cancelledBooking.id()))
                .isEqualTo("CANCELLED");
        assertSeatInvariant(id, 10, 0);
    }

    @Test void confirmedBookingPreventsCancellationWithoutChangingAnything() throws Exception {
        Long id = createTrip();
        var confirmed = bookingService.create(user, new BookingRequest(id, "Passenger", "0901234567", 2), null);
        mockMvc.perform(delete("/api/admin/trips/" + id).header("Authorization", token(admin)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("TRIP_CONFLICT"));
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM trips WHERE id = ?", String.class, id))
                .isEqualTo("SCHEDULED");
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, confirmed.id()))
                .isEqualTo("CONFIRMED");
        assertSeatInvariant(id, 10, 2);
    }

    @Test void cancelChecksAuthMissingIdAndNonScheduledStates() throws Exception {
        Long id = createTrip();
        mockMvc.perform(delete("/api/admin/trips/" + id)).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/admin/trips/" + id).header("Authorization", token(user))).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/admin/trips/999999999").header("Authorization", token(admin))).andExpect(status().isNotFound());
        for (String state : List.of("IN_PROGRESS", "COMPLETED")) {
            jdbcTemplate.update("UPDATE trips SET status = ? WHERE id = ?", state, id);
            mockMvc.perform(delete("/api/admin/trips/" + id).header("Authorization", token(admin))).andExpect(status().isConflict());
        }
    }

    @Test @Tag("concurrency") void bookingWaitsForCancellationAndCannotBookCancelledTrip() throws Exception {
        Long id = createTrip();
        Throwable failure = compete(() -> tripService.cancel(id),
                () -> bookingService.create(user, new BookingRequest(id, "Passenger", "0901234567", 1), null));
        assertThat(failure).isInstanceOf(BusinessException.class);
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM trips WHERE id = ?", String.class, id))
                .isEqualTo("CANCELLED");
        assertSeatInvariant(id, 10, 0);
    }

    @Test @Tag("concurrency") void cancellationWaitsForBookingAndThenRejectsConfirmedBooking() throws Exception {
        Long id = createTrip();
        Throwable failure = compete(() -> bookingService.create(user, new BookingRequest(id, "Passenger", "0901234567", 1), null),
                () -> tripService.cancel(id));
        assertThat(failure).isInstanceOf(TripConflictException.class);
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM trips WHERE id = ?", String.class, id))
                .isEqualTo("SCHEDULED");
        assertSeatInvariant(id, 10, 1);
    }

    @Test void bookingAndCancellationInOneTransactionUseCurrentSeats() throws Exception {
        Long id = createTrip();
        new TransactionTemplate(platformTransactionManager).executeWithoutResult(tx -> {
            var bookingResponse = bookingService.create(user, new BookingRequest(id, "First", "0901234567", 3), null);
            assertThat(tripService.getTripById(id).availableSeats()).isEqualTo(7);
            bookingService.cancel(user, false, bookingResponse.id());
            assertThat(tripService.getTripById(id).availableSeats()).isEqualTo(10);
        });
        assertSeatInvariant(id, 10, 0);
    }

    @Test @Tag("concurrency") void concurrentCancellationsRestoreSeatsOnlyOnce() throws Exception {
        Long id = createTrip();
        var bookingResponse = bookingService.create(user, new BookingRequest(id, "First", "0901234567", 3), null);
        Throwable failure = compete(() -> bookingService.cancel(user, false, bookingResponse.id()),
                () -> bookingService.cancel(admin, true, bookingResponse.id()));

        assertThat(failure).isInstanceOf(BusinessException.class).hasMessage("Booking is already cancelled");
        assertSeatInvariant(id, 10, 0);
    }

    @Test @Tag("concurrency") void twoDifferentUsersCannotBookTheFinalSeat() throws Exception {
        Long id = createTrip();
        bookingService.create(user, new BookingRequest(id, "Existing", "0901234567", 9), null);
        Throwable failure = compete(() -> bookingService.create(user, new BookingRequest(id, "First", "0901234567", 1), null),
                () -> bookingService.create(otherUser, new BookingRequest(id, "Second", "0901234567", 1), null));
        assertThat(failure).isInstanceOf(InsufficientSeatsException.class);
        assertSeatInvariant(id, 10, 10);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM bookings WHERE trip_id = ? AND user_id = ?", Integer.class, id, otherUser)).isZero();
    }

    @Test void adminBookingListIncludesMultipleUsersAndCombinesFiltersWithoutSecrets() throws Exception {
        Long id = createTrip();
        var first = bookingService.create(user, new BookingRequest(id, "First", "0901234567", 2), null);
        var second = bookingService.create(otherUser, new BookingRequest(id, "Second", "0901234567", 1), null);
        bookingService.cancel(otherUser, false, second.id());
        for (Long actor : List.of(admin, superAdmin)) {
            mockMvc.perform(get("/api/admin/bookings").header("Authorization", token(actor)).param("tripId", id.toString()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(2))
                    .andExpect(jsonPath("$.content[0].password").doesNotExist())
                    .andExpect(jsonPath("$.content[0].email").doesNotExist())
                    .andExpect(jsonPath("$.content[0].user").doesNotExist());
        }
        mockMvc.perform(get("/api/admin/bookings").header("Authorization", token(admin)).param("userId", user.toString())
                .param("tripId", id.toString()).param("status", "CONFIRMED"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(first.id()));
        mockMvc.perform(get("/api/admin/bookings").header("Authorization", token(admin)).param("status", "CANCELLED")
                .param("userId", otherUser.toString())).andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(second.id()));
        mockMvc.perform(get("/api/admin/bookings").header("Authorization", token(admin)).param("userId", user.toString())
                .param("status", "CANCELLED")).andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(0));
        mockMvc.perform(get("/api/admin/bookings").header("Authorization", token(superAdmin))).andExpect(status().isOk());
    }

    @Test void bookingListRequiresAdminAndRejectsInvalidFilters() throws Exception {
        mockMvc.perform(get("/api/admin/bookings")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/bookings").header("Authorization", token(user))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/bookings").header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/bookings").header("Authorization", token(admin)).param("status", "INVALID"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/bookings").header("Authorization", token(admin)).param("userId", "invalid"))
                .andExpect(status().isBadRequest());
    }

    @Test void bothAdminRolesUseExistingBookingDetailAndCancellationWhileUserOwnershipRemainsEnforced() throws Exception {
        Long id = createTrip();
        for (Long actor : List.of(admin, superAdmin)) {
            var bookingResponse = bookingService.create(user, new BookingRequest(id, "Passenger", "0901234567", 1), null);
            mockMvc.perform(get("/api/bookings/" + bookingResponse.id()).header("Authorization", token(otherUser)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(delete("/api/bookings/" + bookingResponse.id()).header("Authorization", token(otherUser)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/bookings/" + bookingResponse.id()).header("Authorization", token(actor)))
                    .andExpect(status().isOk());
            mockMvc.perform(delete("/api/bookings/" + bookingResponse.id()).header("Authorization", token(actor)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        }
        assertSeatInvariant(id, 10, 0);
    }

    @Test void swaggerHasExactlyFiveAdminOperationsAndUsesExistingBearerScheme() throws Exception {
        var document = objectMapper.readTree(mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        var paths = document.get("paths");
        for (String path : List.of("/api/admin/trips", "/api/admin/trips/{tripId}", "/api/admin/bookings")) {
            var item = paths.get(path);
            assertThat(item).isNotNull();
            item.properties().forEach(entry -> assertThat(entry.getValue().get("security").toString()).contains("bearerAuth"));
        }
        assertThat(paths.get("/api/admin/trips").size()).isEqualTo(2);
        assertThat(paths.get("/api/admin/trips").get("post").get("responses").has("201")).isTrue();
        assertThat(paths.get("/api/admin/trips/{tripId}").size()).isEqualTo(2);
        assertThat(paths.get("/api/admin/bookings").size()).isEqualTo(1);
        assertThat(paths.has("/api/admin/bookings/{bookingId}")).isFalse();
        assertThat(paths.has("/api/admin/bookings/{bookingId}/status")).isFalse();
        assertThat(document.at("/components/securitySchemes/bearerAuth/scheme").asText()).isEqualTo("bearer");
    }

    @Test void flushedTripUpdateRollsBackVehicleSeatsAndPriceWhenTransactionFails() throws Exception {
        Long id = createTrip();
        bookingService.create(user, new BookingRequest(id, "Passenger", "0901234567", 3), null);
        Long replacement = insertVehicle(5);
        assertThatThrownBy(() -> new TransactionTemplate(platformTransactionManager).executeWithoutResult(tx -> {
            tripService.update(id, request(replacement));
            throw new IllegalStateException("Force transaction rollback after trip flush");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(jdbcTemplate.queryForObject("SELECT vehicle_id FROM trips WHERE id = ?", Long.class, id))
                .isEqualTo(vehicle);
        assertSeatInvariant(id, 10, 3);
    }

    @Test void updatingTripPreservesOtherManagedEntitiesAndTheirPendingChanges() throws Exception {
        Long id = createTrip();
        var bookingResponse = bookingService.create(user, new BookingRequest(id, "Passenger", "0901234567", 3), null);
        Long replacement = insertVehicle(5);
        new TransactionTemplate(platformTransactionManager).executeWithoutResult(tx -> {
            var managedBooking = entityManager.find(com.example.busbooking.entity.BookingEntity.class, bookingResponse.id());
            managedBooking.setPassengerName("Updated passenger");
            var updated = tripService.update(id, request(replacement));
            assertThat(updated.vehicle().seatCapacity()).isEqualTo(5);
            assertThat(updated.availableSeats()).isEqualTo(2);
            assertThat(entityManager.contains(managedBooking)).isTrue();
            managedBooking.setPassengerPhone("0907654321");
        });
        assertThat(jdbcTemplate.queryForObject("SELECT passenger_name FROM bookings WHERE id = ?", String.class, bookingResponse.id()))
                .isEqualTo("Updated passenger");
        assertThat(jdbcTemplate.queryForObject("SELECT passenger_phone FROM bookings WHERE id = ?", String.class, bookingResponse.id()))
                .isEqualTo("0907654321");
        assertSeatInvariant(id, 5, 3);
    }

    @Test void inactiveRouteAndMaintenanceVehicleAreRejectedForCreateAndUpdate() throws Exception {
        Long id = createTrip();
        jdbcTemplate.update("UPDATE routes SET status = 'INACTIVE' WHERE id = ?", route);
        for (var request : List.of(post("/api/admin/trips"), put("/api/admin/trips/" + id))) {
            mockMvc.perform(request.header("Authorization", token(admin)).contentType(APPLICATION_JSON).content(body(vehicle)))
                    .andExpect(status().isBadRequest());
        }
        jdbcTemplate.update("UPDATE routes SET status = 'ACTIVE' WHERE id = ?", route);
        jdbcTemplate.update("UPDATE vehicles SET status = 'MAINTENANCE' WHERE id = ?", vehicle);
        for (var request : List.of(post("/api/admin/trips"), put("/api/admin/trips/" + id))) {
            mockMvc.perform(request.header("Authorization", token(admin)).contentType(APPLICATION_JSON).content(body(vehicle)))
                    .andExpect(status().isBadRequest());
        }
        assertSeatInvariant(id, 10, 0);
    }
}
