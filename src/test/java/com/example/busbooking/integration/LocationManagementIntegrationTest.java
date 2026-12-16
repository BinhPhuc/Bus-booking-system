package com.example.busbooking.integration;

import com.example.busbooking.dto.location.request.LocationRequest;
import com.example.busbooking.dto.location.response.LocationResponse;
import com.example.busbooking.security.JwtService;
import com.example.busbooking.service.LocationService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LocationManagementIntegrationTest {
    private static final String LOCATION_LIST_KEY = "busbooking:locations:list:v1";

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired JwtService jwtService;
    @Autowired StringRedisTemplate stringRedisTemplate;
    @Autowired @Qualifier("locationRedisCacheManager") CacheManager cacheManager;
    @Autowired LocationService locationService;
    @Autowired TransactionTemplate transactionTemplate;
    String suffix;
    Long admin;
    Long user;

    @BeforeEach void seedUsers() {
        suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        admin = insertUser("ADMIN", "admin");
        user = insertUser("USER", "user");
    }

    @AfterEach void cleanup() {
        jdbcTemplate.update("DELETE FROM routes WHERE origin_id IN (SELECT id FROM locations WHERE name LIKE ?) OR destination_id IN (SELECT id FROM locations WHERE name LIKE ?)",
                "%" + suffix + "%", "%" + suffix + "%");
        jdbcTemplate.update("DELETE FROM locations WHERE name LIKE ? OR address LIKE ?", "%" + suffix + "%", "%" + suffix + "%");
        jdbcTemplate.update("DELETE FROM users WHERE id IN (?, ?)", admin, user);
    }

    @Test void publicListSearchesCaseInsensitivelyAndReturnsFullResponse() throws Exception {
        jdbcTemplate.update("INSERT INTO locations(name,province,address) VALUES (?, ?, ?)",
                "Bến xe " + suffix, "Hà Nội", "Đường " + suffix);

        mockMvc.perform(get("/api/locations").param("q", "  hÀ   nỘi  "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Bến xe " + suffix))
                .andExpect(jsonPath("$[0].province").value("Hà Nội"))
                .andExpect(jsonPath("$[0].address").value("Đường " + suffix))
                .andExpect(jsonPath("$[0].id").isNumber());
        mockMvc.perform(get("/api/locations").param("q", " "))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/locations").param("q", "x".repeat(101)))
                .andExpect(status().isBadRequest());
    }

    @Test void adminCanCreateAndDuplicateVariantsReturn409() throws Exception {
        String body = body("  Bến   xe " + suffix + "  ", "  Hà   Nội ", " Đường  " + suffix);
        String expectedLocation = mockMvc.perform(post("/api/admin/locations").header("Authorization", token(admin))
                        .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Bến xe " + suffix))
                .andExpect(jsonPath("$.province").value("Hà Nội"))
                .andExpect(jsonPath("$.address").value("Đường " + suffix))
                .andReturn().getResponse().getHeader("Location");
        assertThat(expectedLocation).startsWith("/api/admin/locations/");

        mockMvc.perform(post("/api/admin/locations").header("Authorization", token(admin))
                        .contentType(APPLICATION_JSON)
                        .content(body(("BẾN XE " + suffix).toUpperCase(), "hà nội", "đường " + suffix)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("LOCATION_ALREADY_EXISTS"));
    }

    @Test void updateIsFullReplacementAndAllowsReferencedLocation() throws Exception {
        Long origin = insertLocation("Origin " + suffix);
        Long destination = insertLocation("Destination " + suffix);
        jdbcTemplate.update("INSERT INTO routes(origin_id,destination_id,estimated_duration_minutes,status) VALUES (?, ?, 60, 'ACTIVE')",
                origin, destination);

        mockMvc.perform(put("/api/admin/locations/" + origin).header("Authorization", token(admin))
                        .contentType(APPLICATION_JSON).content(body("Updated " + suffix, "Province", "Address")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Updated " + suffix));
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM routes WHERE origin_id = ?", Integer.class, origin)).isOne();

        mockMvc.perform(put("/api/admin/locations/" + origin).header("Authorization", token(admin))
                        .contentType(APPLICATION_JSON).content("{\"name\":\"Only name\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/admin/locations/999999999").header("Authorization", token(admin))
                        .contentType(APPLICATION_JSON).content(body("Missing", "Province", "Address")))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/admin/locations/" + origin).header("Authorization", token(admin)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("LOCATION_IN_USE"));
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM locations WHERE id = ?", Integer.class, origin)).isOne();
    }

    @Test void adminEndpointsEnforceRolesAndStrictJson() throws Exception {
        mockMvc.perform(get("/api/admin/locations")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/locations").header("Authorization", token(user))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/locations").header("Authorization", token(admin))).andExpect(status().isOk());
        mockMvc.perform(delete("/api/admin/locations/1").header("Authorization", token(user)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/locations").header("Authorization", token(admin))
                        .contentType(APPLICATION_JSON)
                        .content(body("Strict " + suffix, "Province", "Address").replace("}", ",\"status\":\"ACTIVE\"}")))
                .andExpect(status().isBadRequest());
    }

    @Test void unfilteredListUsesRedisAndRefreshesAfterEachAdminChange() throws Exception {
        String directInsert = "Uncached " + suffix;
        String created = "Created " + suffix;
        String updated = "Updated " + suffix;
        stringRedisTemplate.delete(LOCATION_LIST_KEY);
        try {
            mockMvc.perform(get("/api/locations")).andExpect(status().isOk());
            assertThat(stringRedisTemplate.getExpire(LOCATION_LIST_KEY, TimeUnit.HOURS)).isBetween(23L, 24L);
            insertLocation(directInsert);
            mockMvc.perform(get("/api/locations").param("q", " "))
                    .andExpect(jsonPath("$[*].name", not(hasItem(directInsert))));
            mockMvc.perform(get("/api/locations").param("q", suffix))
                    .andExpect(jsonPath("$[*].name", hasItem(directInsert)));

            String locationUrl = mockMvc.perform(post("/api/admin/locations").header("Authorization", token(admin))
                            .contentType(APPLICATION_JSON).content(body(created, "Province", "Address")))
                    .andExpect(status().isCreated()).andReturn().getResponse().getHeader("Location");
            mockMvc.perform(get("/api/locations"))
                    .andExpect(jsonPath("$[*].name", hasItem(created)))
                    .andExpect(jsonPath("$[*].name", hasItem(directInsert)));
            assertThat(locationService.list(null)).extracting(LocationResponse::name).contains(created, directInsert);

            mockMvc.perform(put(locationUrl).header("Authorization", token(admin))
                            .contentType(APPLICATION_JSON).content(body(updated, "Province", "Address")))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/locations"))
                    .andExpect(jsonPath("$[*].name", hasItem(updated)))
                    .andExpect(jsonPath("$[*].name", not(hasItem(created))));

            mockMvc.perform(delete(locationUrl).header("Authorization", token(admin)))
                    .andExpect(status().isNoContent());
            mockMvc.perform(get("/api/locations"))
                    .andExpect(jsonPath("$[*].name", not(hasItem(updated))));
            String cached = stringRedisTemplate.opsForValue().get(LOCATION_LIST_KEY);
            mockMvc.perform(delete(locationUrl).header("Authorization", token(admin)))
                    .andExpect(status().isNotFound());
            assertThat(stringRedisTemplate.opsForValue().get(LOCATION_LIST_KEY)).isEqualTo(cached);
        } finally {
            stringRedisTemplate.delete(LOCATION_LIST_KEY);
        }
    }

    @Test void unreadableCacheFallsBackToDatabaseWithoutEvictingTheKey() {
        var name = "Refresh " + suffix;
        insertLocation(name);
        var marker = "invalidated:" + UUID.randomUUID();
        stringRedisTemplate.opsForValue().set(LOCATION_LIST_KEY, marker);
        try {
            assertThat(locationService.list(null)).extracting(LocationResponse::name).contains(name);
            assertThat(stringRedisTemplate.opsForValue().get(LOCATION_LIST_KEY)).isEqualTo(marker);
        } finally {
            stringRedisTemplate.delete(LOCATION_LIST_KEY);
        }
    }

    @Test void transactionReadsItsOwnWritesAndRollbackPreservesCachedList() {
        stringRedisTemplate.delete(LOCATION_LIST_KEY);
        try {
            locationService.list("");
            String cached = stringRedisTemplate.opsForValue().get(LOCATION_LIST_KEY);
            assertThat(cached).isNotNull();

            transactionTemplate.executeWithoutResult(transaction -> {
                LocationResponse created = locationService.create(new LocationRequest("Pending " + suffix, "Province", "Address"));
                assertThat(locationService.list("")).contains(created);
                assertThat(stringRedisTemplate.opsForValue().get(LOCATION_LIST_KEY)).isEqualTo(cached);
                transaction.setRollbackOnly();
            });

            assertThat(stringRedisTemplate.opsForValue().get(LOCATION_LIST_KEY)).isEqualTo(cached);
            assertThat(locationService.list(suffix)).isEmpty();
        } finally {
            stringRedisTemplate.delete(LOCATION_LIST_KEY);
        }
    }

    @Test void invalidationPreventsAnOlderReadFromRestoringTheCache() throws Exception {
        var cache = cacheManager.getCache("locations");
        var stale = List.of(new LocationResponse(1L, "Stale", "Province", "Address"));
        var locationRequest = new LocationRequest("Current " + suffix, "Province", "Address");
        var loading = new CountDownLatch(1);
        stringRedisTemplate.delete(LOCATION_LIST_KEY);
        try (var pool = Executors.newSingleThreadExecutor()) {
            // Hold a cache miss open until the other request has committed its database change.
            var reader = pool.submit(() -> cache.get("list:v1", () -> {
                loading.countDown();
                await().atMost(5, TimeUnit.SECONDS).until(() -> !locationService.list(suffix).isEmpty());
                return stale;
            }));
            assertThat(loading.await(5, TimeUnit.SECONDS)).isTrue();
            var created = locationService.create(locationRequest);
            assertThat(reader.get(5, TimeUnit.SECONDS)).isEqualTo(stale);
            assertThat(locationService.list("")).contains(created).doesNotContainAnyElementsOf(stale);
        } finally {
            stringRedisTemplate.delete(LOCATION_LIST_KEY);
        }
    }

    @Test void concurrentDuplicateCreatesAllowExactlyOneLocation() throws Exception {
        String request = body("Concurrent " + suffix, "Province", "Address " + suffix);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executorService = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> create = () -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) throw new AssertionError("Concurrent create timed out");
                return mockMvc.perform(post("/api/admin/locations").header("Authorization", token(admin))
                                .contentType(APPLICATION_JSON).content(request))
                        .andReturn().getResponse().getStatus();
            };
            Future<Integer> first = executorService.submit(create);
            Future<Integer> second = executorService.submit(create);
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(new Integer[]{first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)})
                    .containsExactlyInAnyOrder(201, 409);
            assertThat(jdbcTemplate.queryForObject("""
                    SELECT count(*) FROM locations
                    WHERE lower(name) = lower(?) AND lower(province) = lower(?) AND lower(address) = lower(?)
                    """, Integer.class, "Concurrent " + suffix, "Province", "Address " + suffix)).isOne();
        } finally {
            executorService.shutdownNow();
        }
    }

    private Long insertUser(String role, String prefix) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO users(full_name,email,password,phone,role_id,status,email_verified)
                VALUES ('Test', ?, 'test-hash', '0901234567',
                        (SELECT id FROM roles WHERE name = ?), 'ACTIVE', true) RETURNING id
                """, Long.class, prefix + suffix + "@location-test.test", role);
    }

    private Long insertLocation(String name) {
        return jdbcTemplate.queryForObject("INSERT INTO locations(name,province,address) VALUES (?, 'Test', ?) RETURNING id",
                Long.class, name, "Address " + suffix);
    }

    private String token(Long userId) {
        return "Bearer " + jwtService.issue(userId).value();
    }

    private String body(String name, String province, String address) {
        return """
                {"name":"%s","province":"%s","address":"%s"}
                """.formatted(name, province, address);
    }
}
