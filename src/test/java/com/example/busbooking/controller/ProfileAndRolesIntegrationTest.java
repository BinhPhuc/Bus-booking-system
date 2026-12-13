package com.example.busbooking.controller;

import com.example.busbooking.dto.auth.request.LoginRequest;
import com.example.busbooking.dto.auth.request.RegisterRequest;
import com.example.busbooking.dto.auth.request.VerifyEmailRequest;
import com.example.busbooking.dto.user.request.UpdateProfileRequest;
import com.example.busbooking.entity.UserEntity;
import com.example.busbooking.enums.RoleName;
import com.example.busbooking.enums.UserStatus;
import com.example.busbooking.exception.AccountNotEligibleException;
import com.example.busbooking.exception.EmailDeliveryException;
import com.example.busbooking.exception.InvalidCredentialsException;
import com.example.busbooking.exception.SuperAdminAlreadyExistsException;
import com.example.busbooking.notification.SmtpEmailVerificationSender;
import com.example.busbooking.repository.RoleRepository;
import com.example.busbooking.repository.UserRepository;
import com.example.busbooking.service.AuthService;
import com.example.busbooking.service.BootstrapSuperAdminService;
import com.example.busbooking.service.EmailOutboxDispatcher;
import com.example.busbooking.service.EmailVerificationService;
import com.example.busbooking.service.RoleManagementService;
import com.example.busbooking.service.UserService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.*;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.ObjectMapper;
import java.util.*;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"auth.rate-limit.login-limit=500", "auth.rate-limit.verify-limit=500"})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(ProfileAndRolesIntegrationTest.AdminFixture.class)
class ProfileAndRolesIntegrationTest {
    private static final String ROOT = "phase4.root@example.com";
    private static final String EMPLOYEE = "phase4.employee@example.com";
    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired AuthService authService;
    @Autowired EmailVerificationService emailVerificationService;
    @Autowired BootstrapSuperAdminService bootstrapSuperAdminService;
    @Autowired UserRepository userRepository;
    @Autowired RoleRepository roleRepository;
    @Autowired RoleManagementService roleManagementService;
    @Autowired UserService userService;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired EmailOutboxDispatcher emailOutboxDispatcher;
    @MockitoBean SmtpEmailVerificationSender smtpEmailVerificationSender;
    private final Map<String, String> codes = new ConcurrentHashMap<>();

    @BeforeEach
    void setup() {
        cleanup();
        doAnswer(call -> { codes.put(call.getArgument(0), call.getArgument(1)); return null; })
                .when(smtpEmailVerificationSender).send(anyString(), anyString(), any());
    }
    @AfterEach
    void cleanup() { jdbcTemplate.update("DELETE FROM users WHERE email LIKE 'phase4.%@example.com'"); }

    @Test
    void readsAndUpdatesOwnProfileWithExistingJwtAndMatchingAuthMe() throws Exception {
        String token = userToken(EMPLOYEE);
        var original = userRepository.findByEmail(EMPLOYEE).orElseThrow();
        profile(token).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(EMPLOYEE));
        putProfile(token, Map.of("fullName", " Hoang Updated ", "phone", "+84912345678"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value("Hoang Updated"))
                .andExpect(jsonPath("$.phone").value("0912345678"))
                .andExpect(jsonPath("$.emailVerified").value(true))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value("Hoang Updated"));
        var updated = userRepository.findById(original.getId()).orElseThrow();
        assertThat(updated.getPasswordHash()).isEqualTo(original.getPasswordHash());
        assertThat(updated.getRole().getName()).isEqualTo(RoleName.USER);
        assertThat(updated.getCreatedAt()).isEqualTo(original.getCreatedAt());
        assertThat(updated.getUpdatedAt()).isAfterOrEqualTo(original.getUpdatedAt());
    }

    @Test
    void rejectsMissingInvalidAndPrivilegedFieldsWithoutChangingProfile() throws Exception {
        String token = userToken(EMPLOYEE);
        for (String field : List.of("id", "role", "status", "email", "password", "emailVerified", "createdAt", "updatedAt")) {
            var body = new HashMap<String, Object>(Map.of("fullName", "Changed", "phone", "0901234567"));
            body.put(field, "SUPER_ADMIN");
            putProfile(token, body).andExpect(status().isBadRequest());
        }
        putProfile(token, Map.of("fullName", "Changed")).andExpect(status().isBadRequest());
        putProfile(token, Map.of("fullName", " ", "phone", "0901234567")).andExpect(status().isBadRequest());
        putProfile(token, Map.of("fullName", "Changed", "phone", "+14155552671")).andExpect(status().isBadRequest());
        assertThat(userRepository.findByEmail(EMPLOYEE).orElseThrow().getFullName()).isEqualTo("Hoang");
    }

    @Test
    void queryIdDoesNotSelectAnotherAccountAndMissingJwtIs401() throws Exception {
        String token = userToken(EMPLOYEE);
        userToken("phase4.other@example.com");
        long other = userRepository.findByEmail("phase4.other@example.com").orElseThrow().getId();
        mockMvc.perform(get("/api/users/me").param("id", Long.toString(other)).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(EMPLOYEE))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        mockMvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/users/me").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void dedicatedProfileUpdateDoesNotOverwriteConcurrentRoleOrReviveAnIneligibleUser() {
        userToken(EMPLOYEE);
        UserEntity stale = userRepository.findByEmail(EMPLOYEE).orElseThrow();
        jdbcTemplate.update("UPDATE users SET role_id = (SELECT id FROM roles WHERE name = 'ADMIN') WHERE id = ?", stale.getId());
        var userResponse = userService.updateProfile(stale.getId(), new UpdateProfileRequest("Updated", "0912345678"));
        assertThat(userResponse.role()).isEqualTo(RoleName.ADMIN);
        UserEntity updated = userRepository.findById(stale.getId()).orElseThrow();
        assertThat(updated.getRole().getName()).isEqualTo(RoleName.ADMIN);
        assertThat(updated.getPasswordHash()).isEqualTo(stale.getPasswordHash());
        assertThat(updated.isEmailVerified()).isTrue();
        jdbcTemplate.update("UPDATE users SET status = 'INACTIVE' WHERE id = ?", stale.getId());
        assertThatThrownBy(() -> userService.updateProfile(stale.getId(),
                new UpdateProfileRequest("Should not persist", "0901234567")))
                .isInstanceOf(InvalidCredentialsException.class);
        jdbcTemplate.update("UPDATE users SET status = 'ACTIVE', email_verified = FALSE WHERE id = ?", stale.getId());
        assertThatThrownBy(() -> userService.updateProfile(stale.getId(),
                new UpdateProfileRequest("Should not persist", "0901234567")))
                .isInstanceOf(InvalidCredentialsException.class);
        assertThat(userRepository.findById(stale.getId()).orElseThrow().getFullName()).isEqualTo("Updated");
    }

    @Test
    void superAdminMustVerifyOtpBeforeLoginAndCanUseAdminFunctionsAndOwnProfile() throws Exception {
        assertThat(bootstrapSuperAdminService.bootstrap(rootRequest(ROOT))).isEqualTo(BootstrapSuperAdminService.Result.CREATED_VERIFICATION_SENT);
        postJson("/api/auth/login", Map.of("email", ROOT, "password", "Password123"))
                .andExpect(status().isUnauthorized());
        postJson("/api/auth/verify-email", Map.of("email", ROOT, "code", deliveredCode(ROOT))).andExpect(status().isNoContent());
        var response = postJson("/api/auth/login", Map.of("email", ROOT, "password", "Password123"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.user.role").value("SUPER_ADMIN")).andReturn();
        String token = objectMapper.readTree(response.getResponse().getContentAsString()).get("token").asString();
        profile(token).andExpect(status().isOk()).andExpect(jsonPath("$.role").value("SUPER_ADMIN"));
        putProfile(token, Map.of("fullName", "Root Updated", "phone", "0901234567")).andExpect(status().isOk());
        admin(token).andExpect(status().isOk());
    }

    @Test
    void onlySuperAdminCanPromoteAndDemoteAndOldJwtSeesTheNewRole() throws Exception {
        String root = rootToken();
        String employee = userToken(EMPLOYEE);
        long target = userRepository.findByEmail(EMPLOYEE).orElseThrow().getId();
        changeRole(employee, target, "ADMIN").andExpect(status().isForbidden());
        admin(employee).andExpect(status().isForbidden());
        changeRole(root, target, "ADMIN").andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ADMIN"));
        admin(employee).andExpect(status().isOk());
        changeRole(employee, target, "USER").andExpect(status().isForbidden());
        changeRole(root, target, "USER").andExpect(status().isOk()).andExpect(jsonPath("$.role").value("USER"));
        admin(employee).andExpect(status().isForbidden());
    }

    @Test
    void cannotCreateAnotherSuperAdminOrChangeTheSuperAdminsRole() throws Exception {
        String root = rootToken();
        userToken(EMPLOYEE);
        long id = userRepository.findByEmail(EMPLOYEE).orElseThrow().getId();
        changeRole(root, id, "SUPER_ADMIN").andExpect(status().isBadRequest());
        changeRole(root, userRepository.findByRoleName(RoleName.SUPER_ADMIN).orElseThrow().getId(), "USER").andExpect(status().isForbidden());
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM users u JOIN roles r ON r.id = u.role_id WHERE r.name = 'SUPER_ADMIN'", Long.class))
                .isEqualTo(1L);
    }

    @Test
    void numericRoleValuesAre400AndNeverChangeTheTargetRole() throws Exception {
        String root = rootToken();
        userToken(EMPLOYEE);
        long id = userRepository.findByEmail(EMPLOYEE).orElseThrow().getId();
        for (String value : List.of("0", "1", "\"0\"", "\"1\"")) {
            mockMvc.perform(put("/api/admin/users/" + id + "/role")
                            .header("Authorization", "Bearer " + root)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"role\":" + value + "}"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("INVALID_REQUEST"));
            assertThat(userRepository.findById(id).orElseThrow().getRole().getName()).isEqualTo(RoleName.USER);
        }
        changeRole(root, id, "ADMIN").andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ADMIN"));
        changeRole(root, id, "USER").andExpect(status().isOk()).andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    void promotionRequiresVerifiedActiveTargetButDemotionCanRevokeAnInactiveAdminsRole() throws Exception {
        String root = rootToken();
        authService.register(registration(EMPLOYEE));
        long id = userRepository.findByEmail(EMPLOYEE).orElseThrow().getId();
        changeRole(root, id, "ADMIN").andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("ACCOUNT_NOT_ELIGIBLE"));
        emailVerificationService.verify(new VerifyEmailRequest(EMPLOYEE, deliveredCode(EMPLOYEE)));
        jdbcTemplate.update("UPDATE users SET status = 'INACTIVE' WHERE id = ?", id);
        changeRole(root, id, "ADMIN").andExpect(status().isConflict());
        jdbcTemplate.update("UPDATE users SET status = 'ACTIVE' WHERE id = ?", id);
        changeRole(root, id, "ADMIN").andExpect(status().isOk());
        jdbcTemplate.update("UPDATE users SET status = 'INACTIVE', email_verified = FALSE WHERE id = ?", id);
        changeRole(root, id, "USER").andExpect(status().isOk());
        var stored = userRepository.findById(id).orElseThrow();
        assertThat(stored.getStatus()).isEqualTo(UserStatus.INACTIVE);
        assertThat(stored.isEmailVerified()).isFalse();
    }

    @Test
    void missingTargetIs404AndRoleRequestCannotOverrideActorOrOtherFields() throws Exception {
        String root = rootToken();
        changeRole(root, Long.MAX_VALUE, "ADMIN").andExpect(status().isNotFound());
        long id = userRepository.findByRoleName(RoleName.SUPER_ADMIN).orElseThrow().getId();
        mockMvc.perform(put("/api/admin/users/" + id + "/role").header("Authorization", "Bearer " + root)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(Map.of("role", "ADMIN", "actorId", 999))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/admin/users/1/role").contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void serviceChecksLockedActorAndTargetBeforeUpdatingRoles() {
        rootToken(); userToken(EMPLOYEE);
        long actor = userRepository.findByRoleName(RoleName.SUPER_ADMIN).orElseThrow().getId();
        long target = userRepository.findByEmail(EMPLOYEE).orElseThrow().getId();
        jdbcTemplate.update("UPDATE users SET status = 'INACTIVE' WHERE id = ?", actor);
        assertThatThrownBy(() -> roleManagementService.changeRole(actor, target, RoleName.ADMIN)).isInstanceOf(InvalidCredentialsException.class);
        jdbcTemplate.update("UPDATE users SET status = 'ACTIVE' WHERE id = ?", actor);
        jdbcTemplate.update("UPDATE users SET email_verified = FALSE WHERE id = ?", target);
        assertThatThrownBy(() -> roleManagementService.changeRole(actor, target, RoleName.ADMIN)).isInstanceOf(AccountNotEligibleException.class);
        assertThat(userRepository.findById(target).orElseThrow().getRole().getName()).isEqualTo(RoleName.USER);
    }

    @Test
    void bootstrapIsIdempotentAndCannotPromoteAnExistingUserOrReplaceRoot() {
        userToken(EMPLOYEE);
        var before = userRepository.findByEmail(EMPLOYEE).orElseThrow();
        assertThatThrownBy(() -> bootstrapSuperAdminService.bootstrap(rootRequest(EMPLOYEE))).isInstanceOf(IllegalStateException.class);
        assertThat(userRepository.findById(before.getId()).orElseThrow().getPasswordHash()).isEqualTo(before.getPasswordHash());
        assertThat(userRepository.findById(before.getId()).orElseThrow().getRole().getName()).isEqualTo(RoleName.USER);
        bootstrapSuperAdminService.bootstrap(rootRequest(ROOT));
        UserEntity root = userRepository.findByRoleName(RoleName.SUPER_ADMIN).orElseThrow();
        assertThat(bootstrapSuperAdminService.bootstrap(new RegisterRequest(null, ROOT, null, null)))
                .isEqualTo(BootstrapSuperAdminService.Result.ALREADY_PRESENT);
        assertThat(userRepository.findByRoleName(RoleName.SUPER_ADMIN).orElseThrow().getPasswordHash())
                .isEqualTo(root.getPasswordHash());
        emailOutboxDispatcher.dispatchDue();
        verify(smtpEmailVerificationSender, times(1)).send(eq(ROOT), anyString(), any());
        assertThatThrownBy(() -> bootstrapSuperAdminService.bootstrap(rootRequest("phase4.other-root@example.com")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void databaseConstraintPreventsASecondSuperAdminEvenIfTheFirstIsInactive() {
        bootstrapSuperAdminService.bootstrap(rootRequest(ROOT));
        var root = userRepository.findByRoleName(RoleName.SUPER_ADMIN).orElseThrow();
        jdbcTemplate.update("UPDATE users SET status = 'INACTIVE' WHERE id = ?", root.getId());
        var second = new UserEntity(null, "Second", "phase4.second-root@example.com", root.getPasswordHash(), "0901234567",
                roleRepository.findByName(RoleName.SUPER_ADMIN).orElseThrow(), UserStatus.ACTIVE, false);
        assertThatThrownBy(() -> emailVerificationService.register(second)).isInstanceOf(SuperAdminAlreadyExistsException.class);
        assertThat(userRepository.findByRoleName(RoleName.SUPER_ADMIN).orElseThrow().getId()).isEqualTo(root.getId());
    }

    @Test
    void concurrentBootstrapOfSameEmailCreatesOneSuperAdminAndOneEmail() throws Exception {
        var outcomes = parallel(() -> bootstrapSuperAdminService.bootstrap(rootRequest(ROOT)).name());
        assertThat(outcomes).containsExactlyInAnyOrder("CREATED_VERIFICATION_SENT", "ALREADY_PRESENT");
        emailOutboxDispatcher.dispatchDue();
        verify(smtpEmailVerificationSender, times(1)).send(eq(ROOT), anyString(), any());
        assertThat(userRepository.findByRoleName(RoleName.SUPER_ADMIN)).isPresent();
    }

    @Test
    void concurrentBootstrapOfDifferentEmailsCannotCreateTwoSuperAdmins() throws Exception {
        var sequence = new java.util.concurrent.atomic.AtomicInteger();
        var outcomes = parallel(() -> {
            String email = sequence.incrementAndGet() == 1 ? ROOT : "phase4.other-root@example.com";
            try { bootstrapSuperAdminService.bootstrap(rootRequest(email)); return "created"; }
            catch (IllegalStateException rejected) { return "rejected"; }
        });
        assertThat(outcomes).containsExactlyInAnyOrder("created", "rejected");
        emailOutboxDispatcher.dispatchDue();
        verify(smtpEmailVerificationSender, times(1)).send(anyString(), anyString(), any());
    }

    @Test
    void bootstrapSmtpFailureLeavesPendingRootRecoverableByResend() throws Exception {
        doThrow(new EmailDeliveryException()).when(smtpEmailVerificationSender).send(anyString(), anyString(), any());
        assertThat(bootstrapSuperAdminService.bootstrap(rootRequest(ROOT))).isEqualTo(BootstrapSuperAdminService.Result.CREATED_VERIFICATION_SENT);
        assertThat(emailOutboxDispatcher.dispatchDue().failed()).isEqualTo(1);
        assertThat(userRepository.findByRoleName(RoleName.SUPER_ADMIN).orElseThrow().isEmailVerified()).isFalse();
        doAnswer(call -> { codes.put(call.getArgument(0), call.getArgument(1)); return null; })
                .when(smtpEmailVerificationSender).send(anyString(), anyString(), any());
        jdbcTemplate.update("UPDATE email_verifications SET sent_at = sent_at - INTERVAL '61 seconds' WHERE user_id = (SELECT id FROM users WHERE email = ?)", ROOT);
        postJson("/api/auth/resend-verification", Map.of("email", ROOT)).andExpect(status().isAccepted());
        postJson("/api/auth/verify-email", Map.of("email", ROOT, "code", deliveredCode(ROOT))).andExpect(status().isNoContent());
        postJson("/api/auth/login", Map.of("email", ROOT, "password", "Password123")).andExpect(status().isOk());
    }

    // Mail is queued by register/resend; the test runs the outbox instead of the background worker.
    private String deliveredCode(String email) { emailOutboxDispatcher.dispatchDue(); return codes.get(email); }
    private String rootToken() {
        bootstrapSuperAdminService.bootstrap(rootRequest(ROOT));
        emailVerificationService.verify(new VerifyEmailRequest(ROOT, deliveredCode(ROOT)));
        return authService.login(new LoginRequest(ROOT, "Password123")).token();
    }
    private String userToken(String email) {
        authService.register(registration(email));
        emailVerificationService.verify(new VerifyEmailRequest(email, deliveredCode(email)));
        return authService.login(new LoginRequest(email, "Password123")).token();
    }
    private RegisterRequest registration(String email) { return new RegisterRequest("Hoang", email, "Password123", "0901234567"); }
    private RegisterRequest rootRequest(String email) { return new RegisterRequest("Root", email, "Password123", "0901234567"); }
    private ResultActions profile(String token) throws Exception {
        return mockMvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token));
    }
    private ResultActions admin(String token) throws Exception {
        return mockMvc.perform(get("/api/admin/phase4-check").header("Authorization", "Bearer " + token));
    }
    private ResultActions putProfile(String token, Object body) throws Exception {
        return mockMvc.perform(put("/api/users/me").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(body)));
    }
    private ResultActions changeRole(String token, long userId, String role) throws Exception {
        return mockMvc.perform(put("/api/admin/users/" + userId + "/role").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(Map.of("role", role))));
    }
    private ResultActions postJson(String path, Object body) throws Exception {
        return mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(body)));
    }
    private List<String> parallel(Callable<String> operation) throws Exception {
        var executorService = Executors.newFixedThreadPool(2);
        var start = new CyclicBarrier(2);
        Callable<String> timed = () -> { start.await(5, TimeUnit.SECONDS); return operation.call(); };
        try {
            var first = executorService.submit(timed); var second = executorService.submit(timed);
            return List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
        } finally { executorService.shutdownNow(); executorService.awaitTermination(5, TimeUnit.SECONDS); }
    }
    @RestController
    static class AdminFixture {
        @GetMapping("/api/admin/phase4-check") Map<String, String> check() { return Map.of("result", "ok"); }
    }
}
