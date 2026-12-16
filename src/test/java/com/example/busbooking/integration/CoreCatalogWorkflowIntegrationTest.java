package com.example.busbooking.integration;

import com.example.busbooking.security.JwtService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CoreCatalogWorkflowIntegrationTest {
    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired JwtService jwtService;

    String suffix;
    Long adminId;
    Long userId;
    Long originId;
    Long destinationId;
    Long operatorId;
    Long vehicleId;
    Long routeId;
    Long tripId;

    @BeforeEach void setUp() {
        suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        adminId = insertUser("ADMIN", "admin");
        userId = insertUser("USER", "user");
    }

    @AfterEach void cleanup() {
        if (tripId != null) jdbcTemplate.update("DELETE FROM trips WHERE id = ?", tripId);
        if (routeId != null) jdbcTemplate.update("DELETE FROM routes WHERE id = ?", routeId);
        if (vehicleId != null) jdbcTemplate.update("DELETE FROM vehicles WHERE id = ?", vehicleId);
        if (operatorId != null) jdbcTemplate.update("DELETE FROM bus_operators WHERE id = ?", operatorId);
        if (originId != null) jdbcTemplate.update("DELETE FROM locations WHERE id = ?", originId);
        if (destinationId != null) jdbcTemplate.update("DELETE FROM locations WHERE id = ?", destinationId);
        jdbcTemplate.update("DELETE FROM users WHERE id IN (?, ?)", adminId, userId);
    }

    @Test void completeFourModuleWorkflowHonorsNormalizationRelationsAndLifecycle() throws Exception {
        originId = id(mockMvc.perform(post("/api/admin/locations").header("Authorization", token(adminId))
                        .contentType(APPLICATION_JSON)
                        .content(locationBody("  Bến   đi " + suffix, " Hà   Nội ", " Đường  A " + suffix)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Bến đi " + suffix))
                .andReturn().getResponse().getContentAsString());
        destinationId = id(mockMvc.perform(post("/api/admin/locations").header("Authorization", token(adminId))
                        .contentType(APPLICATION_JSON)
                        .content(locationBody("Bến đến " + suffix, "Hải Phòng", "Đường B " + suffix)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());

        operatorId = id(mockMvc.perform(post("/api/admin/operators").header("Authorization", token(adminId))
                        .contentType(APPLICATION_JSON).content(operatorCreateBody()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.phone").value("0901234567"))
                .andExpect(jsonPath("$.email").value("contact." + suffix + "@example.com"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn().getResponse().getContentAsString());

        vehicleId = id(mockMvc.perform(post("/api/admin/vehicles").header("Authorization", token(adminId))
                        .contentType(APPLICATION_JSON).content(vehicleCreateBody()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.licensePlate").value("51A" + suffix.toUpperCase()))
                .andExpect(jsonPath("$.vehicleType").value("Giường nằm"))
                .andExpect(jsonPath("$.operator.id").value(operatorId))
                .andReturn().getResponse().getContentAsString());

        routeId = id(mockMvc.perform(post("/api/admin/routes").header("Authorization", token(adminId))
                        .contentType(APPLICATION_JSON).content(routeCreateBody()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.origin.id").value(originId))
                .andExpect(jsonPath("$.destination.id").value(destinationId))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn().getResponse().getContentAsString());

        mockMvc.perform(get("/api/admin/locations").header("Authorization", token(adminId)).param("q", suffix)
                        .param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2));
        mockMvc.perform(get("/api/admin/operators").header("Authorization", token(adminId))
                        .param("q", suffix).param("status", "ACTIVE"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(operatorId));
        mockMvc.perform(get("/api/admin/vehicles").header("Authorization", token(adminId))
                        .param("operatorId", operatorId.toString()).param("status", "ACTIVE"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(vehicleId));
        mockMvc.perform(get("/api/admin/routes").header("Authorization", token(adminId))
                        .param("originId", originId.toString()).param("destinationId", destinationId.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(routeId));

        assertDuplicateRequestsReturn409();
        tripId = jdbcTemplate.queryForObject("""
                INSERT INTO trips(route_id,vehicle_id,departure_time,arrival_time,price,available_seats,status)
                VALUES (?, ?, now(), now() + interval '2 hour', 100000, 40, 'SCHEDULED') RETURNING id
                """, Long.class, routeId, vehicleId);
        assertOperationalDependenciesReturn409();

        mockMvc.perform(put("/api/admin/locations/" + originId).header("Authorization", token(adminId))
                        .contentType(APPLICATION_JSON)
                        .content(locationBody("Bến đi mới " + suffix, "Hà Nội", "Đường A " + suffix)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Bến đi mới " + suffix));
        assertThat(jdbcTemplate.queryForObject("SELECT origin_id FROM routes WHERE id = ?", Long.class, routeId))
                .isEqualTo(originId);
    }

    @Test void allFourAdminModulesEnforceAuthenticationAndRole() throws Exception {
        for (String path : new String[]{"/api/admin/locations", "/api/admin/operators",
                "/api/admin/vehicles", "/api/admin/routes"}) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(path).header("Authorization", token(userId))).andExpect(status().isForbidden());
            mockMvc.perform(get(path).header("Authorization", token(adminId))).andExpect(status().isOk());
        }
    }

    private void assertDuplicateRequestsReturn409() throws Exception {
        mockMvc.perform(post("/api/admin/locations").header("Authorization", token(adminId))
                        .contentType(APPLICATION_JSON)
                        .content(locationBody(("BẾN ĐI " + suffix).toUpperCase(), "hà nội", "đường a " + suffix)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("LOCATION_ALREADY_EXISTS"));
        mockMvc.perform(post("/api/admin/operators").header("Authorization", token(adminId))
                        .contentType(APPLICATION_JSON).content(operatorCreateBody()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("OPERATOR_ALREADY_EXISTS"));
        mockMvc.perform(post("/api/admin/vehicles").header("Authorization", token(adminId))
                        .contentType(APPLICATION_JSON).content(vehicleCreateBody()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("VEHICLE_ALREADY_EXISTS"));
        mockMvc.perform(post("/api/admin/routes").header("Authorization", token(adminId))
                        .contentType(APPLICATION_JSON).content(routeCreateBody()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("ROUTE_ALREADY_EXISTS"));
    }

    private void assertOperationalDependenciesReturn409() throws Exception {
        mockMvc.perform(put("/api/admin/routes/" + routeId).header("Authorization", token(adminId))
                        .contentType(APPLICATION_JSON).content(routeUpdateBody("INACTIVE")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("ROUTE_IN_USE"));
        mockMvc.perform(put("/api/admin/vehicles/" + vehicleId).header("Authorization", token(adminId))
                        .contentType(APPLICATION_JSON).content(vehicleUpdateBody("MAINTENANCE")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("VEHICLE_IN_USE"));
        mockMvc.perform(put("/api/admin/operators/" + operatorId).header("Authorization", token(adminId))
                        .contentType(APPLICATION_JSON).content(operatorUpdateBody("INACTIVE")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("OPERATOR_IN_USE"));
    }

    private Long id(String json) { return ((Number) JsonPath.read(json, "$.id")).longValue(); }
    private String token(Long id) { return "Bearer " + jwtService.issue(id).value(); }

    private Long insertUser(String role, String prefix) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO users(full_name,email,password,phone,role_id,status,email_verified)
                VALUES ('Test', ?, 'test-hash', '0901234567',
                        (SELECT id FROM roles WHERE name = ?), 'ACTIVE', true) RETURNING id
                """, Long.class, prefix + suffix + "@catalog-test.test", role);
    }

    private String locationBody(String name, String province, String address) {
        return "{\"name\":\"%s\",\"province\":\"%s\",\"address\":\"%s\"}"
                .formatted(name, province, address);
    }
    private String operatorCreateBody() {
        return "{\"name\":\"Nhà xe %s\",\"address\":\"Địa chỉ %s\",\"phone\":\"+84901234567\",\"email\":\"CONTACT.%s@EXAMPLE.COM\"}"
                .formatted(suffix, suffix, suffix);
    }
    private String operatorUpdateBody(String status) {
        return "{\"name\":\"Nhà xe %s\",\"address\":\"Địa chỉ %s\",\"phone\":\"0901234567\",\"email\":\"contact.%s@example.com\",\"status\":\"%s\"}"
                .formatted(suffix, suffix, suffix, status);
    }
    private String vehicleCreateBody() {
        return "{\"operatorId\":%d,\"licensePlate\":\"51a %s\",\"vehicleType\":\" Giường   nằm \",\"seatCapacity\":40}"
                .formatted(operatorId, suffix);
    }
    private String vehicleUpdateBody(String status) {
        return "{\"operatorId\":%d,\"licensePlate\":\"51A%s\",\"vehicleType\":\"Giường nằm\",\"seatCapacity\":40,\"status\":\"%s\"}"
                .formatted(operatorId, suffix.toUpperCase(), status);
    }
    private String routeCreateBody() {
        return "{\"originId\":%d,\"destinationId\":%d,\"estimatedDurationMinutes\":120}"
                .formatted(originId, destinationId);
    }
    private String routeUpdateBody(String status) {
        return "{\"originId\":%d,\"destinationId\":%d,\"estimatedDurationMinutes\":120,\"status\":\"%s\"}"
                .formatted(originId, destinationId, status);
    }
}
