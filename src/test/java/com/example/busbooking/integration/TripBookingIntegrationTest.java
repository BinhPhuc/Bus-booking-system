package com.example.busbooking.integration;

import com.example.busbooking.config.BookingConcurrencyProperties;
import com.example.busbooking.dto.booking.request.BookingRequest;
import com.example.busbooking.dto.booking.response.BookingResponse;
import com.example.busbooking.dto.common.PageResponse;
import com.example.busbooking.dto.trip.response.TripResponse;
import com.example.busbooking.filter.BookingConcurrencyLimiter;
import com.example.busbooking.security.JwtService;
import com.example.busbooking.service.BookingService;
import com.example.busbooking.service.TripService;
import io.micrometer.core.instrument.MeterRegistry;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.cache.CacheManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class TripBookingIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtService jwt;
    @Autowired BookingService bookingService;
    @Autowired TripService tripService;
    @Autowired BookingConcurrencyLimiter limiter;
    @Autowired BookingConcurrencyProperties concurrency;
    @Autowired MeterRegistry metrics;
    @Autowired ObjectMapper json;
    @Autowired StringRedisTemplate redis;
    @Autowired CacheManager caches;

    private final String fixture = "it_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    private Long userId;
    private Long otherUserId;
    private Long adminId;
    private Long originId;
    private Long destinationId;
    private Long routeId;
    private Long vehicleId;
    private Long tripId;
    private LocalDate departureDate;

    @BeforeEach
    void seed() {
        String suffix = fixture + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        Long userRole = roleId("USER");
        Long adminRole = roleId("ADMIN");
        userId = insertUser("user_" + suffix + "@example.com", userRole);
        otherUserId = insertUser("other_" + suffix + "@example.com", userRole);
        adminId = insertUser("admin_" + suffix + "@example.com", adminRole);
        originId = insertLocation("Origin " + suffix);
        destinationId = insertLocation("Destination " + suffix);
        routeId = jdbc.queryForObject("""
                INSERT INTO routes (origin_id, destination_id, estimated_duration_minutes, status)
                VALUES (?, ?, 120, 'ACTIVE') RETURNING id
                """, Long.class, originId, destinationId);
        Long operatorId = jdbc.queryForObject("""
                INSERT INTO bus_operators (name, address, phone, email, status)
                VALUES (?, 'Test address', '0900000000', ?, 'ACTIVE') RETURNING id
                """, Long.class, "Operator " + suffix, "operator_" + suffix + "@example.com");
        vehicleId = jdbc.queryForObject("""
                INSERT INTO vehicles (operator_id, license_plate, vehicle_type, seat_capacity, status)
                VALUES (?, ?, 'SLEEPER', 10, 'ACTIVE') RETURNING id
                """, Long.class, operatorId, ("T-" + suffix.substring(0, Math.min(17, suffix.length()))).toUpperCase());
        departureDate = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(2);
        tripId = insertTrip(departureDate.atTime(8, 0), 4, "SCHEDULED");
    }

    @AfterEach
    void clean() {
        jdbc.update("DELETE FROM bookings WHERE user_id IN (?, ?, ?)", userId, otherUserId, adminId);
        jdbc.update("DELETE FROM trips WHERE route_id = ?", routeId);
        jdbc.update("DELETE FROM vehicles WHERE id = ?", vehicleId);
        jdbc.update("DELETE FROM bus_operators WHERE email LIKE ?", "operator_" + fixture + "%");
        jdbc.update("DELETE FROM routes WHERE id = ?", routeId);
        jdbc.update("DELETE FROM locations WHERE id IN (?, ?)", originId, destinationId);
        jdbc.update("DELETE FROM users WHERE id IN (?, ?, ?)", userId, otherUserId, adminId);
    }

    @Test
    @Order(1)
    void tripSearchSupportsFiltersWholeDateAndDetailedResponse() throws Exception {
        insertTrip(departureDate.atTime(23, 59), 3, "SCHEDULED");
        insertTrip(departureDate.plusDays(1).atStartOfDay(), 2, "SCHEDULED");
        insertTrip(departureDate.atTime(12, 0), 2, "CANCELLED");
        insertTrip(departureDate.minusDays(3).atTime(8, 0), 2, "SCHEDULED");

        mvc.perform(get("/api/trips").param("originId", originId.toString()).param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].id").value(tripId));

        MvcResult result = mvc.perform(get("/api/trips")
                        .param("originId", originId.toString())
                        .param("destinationId", destinationId.toString())
                        .param("departureDate", departureDate.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].departureTime").value(departureDate + "T08:00:00"))
                .andExpect(jsonPath("$.content[1].departureTime").value(departureDate + "T23:59:00"))
                .andExpect(jsonPath("$.content[0].route.origin").value(org.hamcrest.Matchers.startsWith("Origin " + fixture)))
                .andExpect(jsonPath("$.content[0].route.destination").value(org.hamcrest.Matchers.startsWith("Destination " + fixture)))
                .andExpect(jsonPath("$.content[0].vehicle.vehicleType").value("SLEEPER"))
                .andExpect(jsonPath("$.content[0].vehicle.operatorName").value(org.hamcrest.Matchers.startsWith("Operator " + fixture)))
                .andReturn();

        TripResponse[] trips = json.treeToValue(json.readTree(result.getResponse().getContentAsString()).get("content"), TripResponse[].class);
        assertThat(trips[0].routeId()).isEqualTo(routeId);
        assertThat(trips[0].vehicleId()).isEqualTo(vehicleId);

        mvc.perform(get("/api/trips")
                        .param("originId", originId.toString())
                        .param("destinationId", destinationId.toString())
                        .param("departureDate", departureDate.toString())
                        .param("page", "1").param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.limit").value(1))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].departureTime").value(departureDate + "T23:59:00"));
    }

    @Test
    @Order(2)
    void tripSearchAndGetHandleEmptyInvalidAndMissingRequests() throws Exception {
        mvc.perform(get("/api/trips").param("page", "-1"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/trips").param("limit", "101"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/trips").param("originId", "not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));
        mvc.perform(get("/api/trips").param("departureDate", "2026-02-30"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/trips").param("originId", "999999999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));
        mvc.perform(get("/api/trips/" + (tripId + 999999)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void tripSearchCachesEachPageAndBookingUsesCurrentSeats() throws Exception {
        var search = get("/api/trips")
                .param("originId", originId.toString())
                .param("destinationId", destinationId.toString())
                .param("departureDate", departureDate.toString())
                .param("limit", "1");
        String keyPrefix = "busbooking:trips:search:v1:" + originId + ":" + destinationId + ":" + departureDate;
        String firstPageKey = keyPrefix + ":0:1";
        String secondPageKey = keyPrefix + ":1:1";
        try {
            mvc.perform(search).andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].availableSeats").value(4));
            assertThat(redis.getExpire(firstPageKey)).isBetween(30L, 45L);

            jdbc.update("UPDATE trips SET available_seats = 1 WHERE id = ?", tripId);
            var cached = tripService.searchTrips(originId, destinationId, departureDate, PageResponse.request(0, 1));
            TripResponse trip = cached.content().getFirst();
            assertThat(trip.availableSeats()).isEqualTo(4);
            assertThat(trip.departureTime()).isEqualTo(departureDate.atTime(8, 0));
            assertThat(trip.price()).isEqualByComparingTo("150000.00");
            mvc.perform(search).andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].availableSeats").value(4));
            mvc.perform(get("/api/trips")
                            .param("originId", originId.toString())
                            .param("destinationId", destinationId.toString())
                            .param("departureDate", departureDate.toString())
                            .param("page", "1").param("limit", "1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.page").value(1))
                    .andExpect(jsonPath("$.content").isEmpty());
            assertThat(redis.getExpire(secondPageKey)).isPositive();

            mvc.perform(get("/api/trips/" + tripId)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.availableSeats").value(1));
            mvc.perform(post("/api/bookings").header("Authorization", "Bearer " + jwt.issue(userId).value())
                            .contentType(APPLICATION_JSON).content("""
                                    {"tripId":%d,"passengerName":"Nguyen Van A","passengerPhone":"0901234567","quantity":2}
                                    """.formatted(tripId)))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.error").value("INSUFFICIENT_SEATS"));

            redis.expireAt(firstPageKey, Instant.EPOCH);
            mvc.perform(search).andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].availableSeats").value(1));
        } finally {
            redis.delete(List.of(firstPageKey, secondPageKey));
        }
    }

    @Test
    @Disabled("Requires ReadThroughCacheWriter.forTrips() to use putIfAbsent instead of the default Redis put")
    void slowerTripSearchCannotOverwriteAnAlreadyCachedPage() {
        var cache = caches.getCache("tripSearch");
        var key = originId + ":" + destinationId + ":" + departureDate + ":0:1";
        var first = new PageResponse<TripResponse>(List.of(), 0, 1, 0, 0);
        var late = new PageResponse<TripResponse>(List.of(), 0, 1, 1, 1);
        try {
            cache.put(key, first);
            cache.put(key, late);
            assertThat(cache.get(key, PageResponse.class)).isEqualTo(first);
        } finally {
            cache.evictIfPresent(key);
        }
    }

    @Test
    void tripSearchSkipsCachingAPageWithAnImminentDeparture() throws Exception {
        LocalDateTime soon = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusSeconds(25).withNano(0);
        Long imminentTripId = insertTrip(soon, 4, "SCHEDULED");
        String key = "busbooking:trips:search:v1:" + originId + ":null:null:0:1";

        mvc.perform(get("/api/trips").param("originId", originId.toString()).param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(imminentTripId));
        assertThat(redis.hasKey(key)).isFalse();
    }

    @Test
    @Order(3)
    void bookingLifecyclePersistsValuesProtectsOwnershipAndRestoresSeats() throws Exception {
        String token = jwt.issue(userId).value();
        String body = """
                {"tripId":%d,"passengerName":"Nguyen Van A","passengerPhone":"0901234567","quantity":2}
                """.formatted(tripId);

        MvcResult created = mvc.perform(post("/api/bookings").header("Authorization", "Bearer " + token)
                        .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tripId").value(tripId))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.unitPrice").value(150000.00))
                .andExpect(jsonPath("$.totalAmount").value(300000.00))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.bookingCode").value(org.hamcrest.Matchers.hasLength(23)))
                .andReturn();
        BookingResponse booking = json.readValue(created.getResponse().getContentAsString(), BookingResponse.class);
        assertThat(jdbc.queryForObject("SELECT available_seats FROM trips WHERE id = ?", Integer.class, tripId)).isEqualTo(2);

        mvc.perform(get("/api/bookings/" + booking.id()).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(booking.id()));
        mvc.perform(get("/api/bookings/" + booking.id()).header("Authorization", "Bearer " + jwt.issue(otherUserId).value()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/bookings/" + booking.id()).header("Authorization", "Bearer " + jwt.issue(adminId).value()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/users/me/bookings").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(booking.id()));
        mvc.perform(delete("/api/bookings/" + booking.id()).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        assertThat(jdbc.queryForObject("SELECT available_seats FROM trips WHERE id = ?", Integer.class, tripId)).isEqualTo(4);
        mvc.perform(delete("/api/bookings/" + booking.id()).header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("BUSINESS_ERROR"));
    }

    @Test
    void sameIdempotencyKeyReplaysBookingAfterSelloutAndRejectsChangedQuantity() throws Exception {
        var request = post("/api/bookings")
                .header("Authorization", "Bearer " + jwt.issue(userId).value())
                .header("Idempotency-Key", fixture)
                .contentType(APPLICATION_JSON);
        var original = new BookingRequest(tripId, "Passenger", "0901234567", 4);
        var changed = new BookingRequest(tripId, "Passenger", "0901234567", 1);

        var created = mvc.perform(request.content(json.writeValueAsString(original)))
                .andExpect(status().isCreated()).andReturn();
        var booking = json.readValue(created.getResponse().getContentAsString(), BookingResponse.class);
        mvc.perform(request)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(booking.id()));
        mvc.perform(request.content(json.writeValueAsString(changed)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("IDEMPOTENCY_KEY_CONFLICT"));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM bookings WHERE trip_id = ?", Long.class, tripId)).isOne();
        assertThat(jdbc.queryForObject("SELECT available_seats FROM trips WHERE id = ?", Integer.class, tripId)).isZero();
    }

    @Test
    @Order(4)
    void bookingRejectsMissingInvalidAuthValidationAndInsufficientSeats() throws Exception {
        String body = """
                {"tripId":%d,"passengerName":"A","passengerPhone":"0901234567","quantity":1}
                """.formatted(tripId);
        mvc.perform(post("/api/bookings").contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/bookings").header("Authorization", "Bearer invalid")
                        .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/bookings").header("Authorization", "Bearer " + jwt.issue(userId).value())
                        .contentType(APPLICATION_JSON).content(body.replace("\"quantity\":1", "\"quantity\":0")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
        String tooMany = body.replace("\"quantity\":1", "\"quantity\":5");
        mvc.perform(post("/api/bookings").header("Authorization", "Bearer " + jwt.issue(userId).value())
                        .contentType(APPLICATION_JSON).content(tooMany))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("INSUFFICIENT_SEATS"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM bookings WHERE trip_id = ?", Long.class, tripId)).isZero();
        assertThat(jdbc.queryForObject("SELECT available_seats FROM trips WHERE id = ?", Integer.class, tripId)).isEqualTo(4);
    }

    @Test
    void bookingLimitRejectsWritesButAllowsReadsAndReleasesPermits() throws Exception {
        String token = "Bearer " + jwt.issue(userId).value();
        var request = new BookingRequest(tripId, "Passenger", "0901234567", 1);
        var booking = bookingService.create(userId, request, null);
        String path = "/api/bookings/" + booking.id();
        var active = metrics.get("booking.concurrency.active").gauge();
        var rejected = metrics.get("booking.concurrency.rejected").counter();
        double initialRejections = rejected.count();

        // Hold all permits without tying up database connections.
        var held = new java.util.ArrayList<MockHttpServletRequest>();
        var response = new MockHttpServletResponse();
        try {
            for (int i = 0; i < concurrency.getMaxConcurrent(); i++) {
                var write = new MockHttpServletRequest("POST", "/api/bookings");
                limiter.preHandle(write, response, this);
                held.add(write);
            }
            assertThat(active.value()).isEqualTo(concurrency.getMaxConcurrent());
            mvc.perform(post("/api/bookings").header("Authorization", token)
                            .contentType(APPLICATION_JSON).content(json.writeValueAsString(request)))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().string("Retry-After", "1"))
                    .andExpect(jsonPath("$.error").value("BOOKING_BUSY"));
            mvc.perform(delete(path).header("Authorization", token))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.error").value("BOOKING_BUSY"));
            mvc.perform(get(path).header("Authorization", token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"));
            assertThat(rejected.count()).isEqualTo(initialRejections + 2);
        } finally {
            held.forEach(write -> limiter.afterCompletion(write, response, this, null));
        }
        mvc.perform(delete(path).header("Authorization", token)).andExpect(status().isOk());
        assertThat(active.value()).isZero();
        assertThat(jdbc.queryForObject("SELECT available_seats FROM trips WHERE id = ?", Integer.class, tripId))
                .isEqualTo(4);
    }

    @Test
    @Order(5)
    void concurrentRequestsCannotOversellSeats() throws Exception {
        jdbc.update("UPDATE trips SET available_seats = 1 WHERE id = ?", tripId);
        String body = """
                {"tripId":%d,"passengerName":"Concurrent","passengerPhone":"0901234567","quantity":1}
                """.formatted(tripId);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> request = () -> mvc.perform(post("/api/bookings")
                            .header("Authorization", "Bearer " + jwt.issue(userId).value())
                            .contentType(APPLICATION_JSON).content(body))
                    .andReturn().getResponse().getStatus();
            Future<Integer> first = pool.submit(request);
            Future<Integer> second = pool.submit(request);
            int firstStatus = first.get(20, TimeUnit.SECONDS);
            int secondStatus = second.get(20, TimeUnit.SECONDS);
            assertNotEquals(firstStatus, secondStatus);
            assertThat(java.util.List.of(firstStatus, secondStatus))
                    .containsExactlyInAnyOrder(201, 409);
            assertThat(jdbc.queryForObject("SELECT available_seats FROM trips WHERE id = ?", Integer.class, tripId)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM bookings WHERE trip_id = ?", Long.class, tripId)).isEqualTo(1L);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @Order(6)
    void bookingSaveFailureRollsBackSeatReservation() {
        assertThatThrownBy(() -> bookingService.create(
                userId, new BookingRequest(tripId, " ", "0901234567", 1), null))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(jdbc.queryForObject("SELECT available_seats FROM trips WHERE id = ?", Integer.class, tripId))
                .isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM bookings WHERE trip_id = ?", Long.class, tripId))
                .isZero();
    }

    private Long roleId(String name) {
        return jdbc.queryForObject("SELECT id FROM roles WHERE name = ?", Long.class, name);
    }

    private Long insertUser(String email, Long roleId) {
        return jdbc.queryForObject("""
                INSERT INTO users (full_name, email, password, phone, role_id, status, email_verified)
                VALUES (?, ?, 'test-hash', '0900000000', ?, 'ACTIVE', TRUE) RETURNING id
                """, Long.class, email, email, roleId);
    }

    private Long insertLocation(String name) {
        return jdbc.queryForObject("""
                INSERT INTO locations (name, province, address)
                VALUES (?, 'Test Province', ?) RETURNING id
                """, Long.class, name, name + " address");
    }

    private Long insertTrip(LocalDateTime departure, int seats, String status) {
        return jdbc.queryForObject("""
                INSERT INTO trips (route_id, vehicle_id, departure_time, arrival_time, price, available_seats, status)
                VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id
                """, Long.class, routeId, vehicleId, departure, departure.plusHours(2),
                new BigDecimal("150000.00"), seats, status);
    }
}
