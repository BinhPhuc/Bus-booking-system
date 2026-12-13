package com.example.busbooking.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import tools.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.*;

// Opt-in. PostgreSQL test + Mailpit are required; credentials below are disposable test fixtures.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1", "spring.mail.host=127.0.0.1",
        "email.outbox.worker-enabled=true", "email.outbox.poll-interval-ms=100", "auth.bootstrap-super-admin.enabled=true",
        "auth.bootstrap-super-admin.password=SmokeRootPassword123",
        "auth.bootstrap-super-admin.full-name=Root Smoke", "auth.bootstrap-super-admin.phone=0901234567"})
@ActiveProfiles("test")
class SuperAdminLiveHttpSmokeIT {
    private static final String ROOT = "live.phase4.root." + UUID.randomUUID() + "@example.com";
    private final String employee = "live.phase4.employee." + UUID.randomUUID() + "@example.com";
    @Value("${local.server.port}") int port;
    @Autowired ObjectMapper objectMapper;
    @Autowired JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void rootEmail(DynamicPropertyRegistry registry) { registry.add("auth.bootstrap-super-admin.email", () -> ROOT); }

    @Test
    void bootstrapsOnlyRootVerifiesBothEmailsUpdatesProfileAndManagesRolesThroughHttp() throws Exception {
        try (var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()) {
            assertThat(post(client, "/api/auth/login", Map.of("email", ROOT, "password", "SmokeRootPassword123")).statusCode())
                .isEqualTo(401);
            verify(client, ROOT);
            String rootToken = login(client, ROOT, "SmokeRootPassword123");
            var registered = post(client, "/api/auth/register", Map.of("fullName", "Employee Smoke", "email", employee,
                    "password", "SmokeEmployee123", "phone", "0901234567"));
            assertThat(registered.statusCode()).isEqualTo(201);
            long employeeId = objectMapper.readTree(registered.body()).get("id").asLong();
            assertThat(objectMapper.readTree(registered.body()).get("role").asString()).isEqualTo("USER");
            verify(client, employee);
            String employeeToken = login(client, employee, "SmokeEmployee123");
            String rolePath = "/api/admin/users/" + employeeId + "/role";
            assertThat(put(client, rolePath, Map.of("role", "ADMIN"), employeeToken).statusCode())
                .isEqualTo(403);
            var profile = put(client, "/api/users/me", Map.of("fullName", "Employee Updated", "phone", "+84912345678"), employeeToken);
            assertThat(profile.statusCode()).isEqualTo(200);
            assertThat(objectMapper.readTree(profile.body()).get("phone").asString()).isEqualTo("0912345678");
            assertThat(put(client, rolePath, Map.of("role", "ADMIN"), rootToken).statusCode()).isEqualTo(200);
            assertThat(objectMapper.readTree(get(client, "/api/users/me", employeeToken).body()).get("role").asString())
                .isEqualTo("ADMIN");
            assertThat(put(client, rolePath, Map.of("role", "USER"), employeeToken).statusCode()).isEqualTo(403);
            assertThat(put(client, rolePath, Map.of("role", "USER"), rootToken).statusCode()).isEqualTo(200);
            assertThat(objectMapper.readTree(get(client, "/api/users/me", employeeToken).body()).get("role").asString())
                .isEqualTo("USER");
            assertThat(objectMapper.readTree(get(client, "/api/users/me", rootToken).body()).get("role").asString())
                .isEqualTo("SUPER_ADMIN");
        } finally {
            jdbcTemplate.update("DELETE FROM users WHERE email IN (?, ?)", ROOT, employee);
        }
    }

    // The outbox worker sends the mail shortly after the request returns, so poll the inbox.
    private String otpFromMailpit(HttpClient httpClient, String email) {
        return org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(10)).until(() -> {
            var inbox = httpClient.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:8025/api/v1/messages"))
                    .timeout(Duration.ofSeconds(5)).GET().build(), HttpResponse.BodyHandlers.ofString());
            assertThat(inbox.statusCode()).isEqualTo(200);
            String code = null;
            for (var message : objectMapper.readTree(inbox.body()).get("messages")) {
                for (var recipient : message.get("To")) {
                    if (email.equals(recipient.get("Address").asString())) {
                        var matcher = Pattern.compile("(?<![0-9])[0-9]{6}(?![0-9])").matcher(message.get("Snippet").asString());
                        if (matcher.find()) { code = matcher.group(); }
                    }
                }
            }
            return code;
        }, Objects::nonNull);
    }

    private void verify(HttpClient httpClient, String email) throws Exception {
        String code = otpFromMailpit(httpClient, email);
        assertThat(post(httpClient, "/api/auth/verify-email", Map.of("email", email, "code", code)).statusCode())
                .isEqualTo(204);
    }

    private String login(HttpClient httpClient, String email, String password) throws Exception {
        var result = post(httpClient, "/api/auth/login", Map.of("email", email, "password", password));
        assertThat(result.statusCode()).isEqualTo(200);
        return objectMapper.readTree(result.body()).get("token").asString();
    }
    private URI url(String path) { return URI.create("http://127.0.0.1:" + port + path); }
    private HttpResponse<String> post(HttpClient httpClient, String path, Object body) throws Exception {
        return send(httpClient, "POST", path, body, null);
    }
    private HttpResponse<String> put(HttpClient httpClient, String path, Object body, String token) throws Exception {
        return send(httpClient, "PUT", path, body, token);
    }
    private HttpResponse<String> get(HttpClient httpClient, String path, String token) throws Exception {
        return send(httpClient, "GET", path, null, token);
    }
    private HttpResponse<String> send(HttpClient httpClient, String method, String path, Object body, String token) throws Exception {
        var builder = HttpRequest.newBuilder(url(path)).timeout(Duration.ofSeconds(10));
        if (token != null) { builder.header("Authorization", "Bearer " + token); }
        if (body != null) { builder.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofByteArray(objectMapper.writeValueAsBytes(body))); }
        else { builder.GET(); }
        return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
