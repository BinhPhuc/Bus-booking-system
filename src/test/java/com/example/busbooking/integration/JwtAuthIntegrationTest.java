package com.example.busbooking.integration;

import com.example.busbooking.dto.auth.request.LoginRequest;
import com.example.busbooking.dto.auth.request.RegisterRequest;
import com.example.busbooking.dto.auth.request.VerifyEmailRequest;
import com.example.busbooking.enums.RoleName;
import com.example.busbooking.exception.InvalidCredentialsException;
import com.example.busbooking.filter.JwtAuthenticationFilter;
import com.example.busbooking.notification.SmtpEmailVerificationSender;
import com.example.busbooking.repository.UserRepository;
import com.example.busbooking.security.AuthenticatedPrincipal;
import com.example.busbooking.security.CurrentUserLoader;
import com.example.busbooking.security.JwtService;
import com.example.busbooking.service.AuthService;
import com.example.busbooking.service.EmailOutboxDispatcher;
import com.example.busbooking.service.EmailVerificationService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest
@ActiveProfiles("test")
class JwtAuthIntegrationTest {
    private static final String EMAIL = "jwt.phase2.hoang@example.com";
    @Autowired private AuthService authService;
    @Autowired private EmailVerificationService emailVerificationService;
    @Autowired private UserRepository userRepository;
    @Autowired private JwtService jwtService;
    @Autowired private CurrentUserLoader currentUserLoader;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private ApplicationContext applicationContext;
    @Autowired private EmailOutboxDispatcher emailOutboxDispatcher;
    @MockitoBean private SmtpEmailVerificationSender smtpEmailVerificationSender;
    private final AtomicReference<String> otp = new AtomicReference<>();

    @BeforeEach
    void setup() {
        cleanup();
        doAnswer(invocation -> {
            otp.set(invocation.getArgument(1));
            return null;
        }).when(smtpEmailVerificationSender).send(eq(EMAIL), anyString(), any());
    }

    @AfterEach
    void cleanup() {
        jdbcTemplate.update("DELETE FROM users WHERE email LIKE 'jwt.phase2.%@example.com'");
        SecurityContextHolder.clearContext();
    }

    @Test
    void productionWiringIssuesRealJwtOnlyAfterEmailVerification() {
        var registered = authService.register(registration());
        assertThat(registered.emailVerified()).isFalse();
        assertThatThrownBy(() -> authService.login(login())).isInstanceOf(InvalidCredentialsException.class);
        emailOutboxDispatcher.dispatchDue();
        emailVerificationService.verify(new VerifyEmailRequest(EMAIL, otp.get()));
        var loginResponse = authService.login(login());
        assertThat(jwtService.verify(loginResponse.token()).userId()).isEqualTo(registered.id());
        assertThat(loginResponse.expiresIn()).isEqualTo(86400);
        assertThat(userRepository.findById(registered.id()).orElseThrow().getPasswordHash()).startsWith("$2a$10$");
    }

    @Test
    void filterUsesDatabaseIdentityAndAppliesRoleChangesToTheSameToken() throws Exception {
        String token = verifiedToken();
        assertThat(authenticate(token).role()).isEqualTo(RoleName.USER);
        jdbcTemplate.update("UPDATE users SET role_id = (SELECT id FROM roles WHERE name = 'ADMIN') WHERE email = ?", EMAIL);
        var authenticatedPrincipal = authenticate(token);
        assertThat(authenticatedPrincipal.role()).isEqualTo(RoleName.ADMIN);
        assertThat(authenticatedPrincipal.email()).isEqualTo(EMAIL);
    }

    @Test
    void validTokenCannotAuthenticateAfterAccountIsDisabled() throws Exception {
        String token = verifiedToken();
        jdbcTemplate.update("UPDATE users SET status = 'INACTIVE' WHERE email = ?", EMAIL);
        assertDenied(token);
        assertThatThrownBy(() -> authService.login(login())).isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void validTokenCannotAuthenticateAfterAccountDeletion() throws Exception {
        String token = verifiedToken();
        jdbcTemplate.update("DELETE FROM users WHERE email = ?", EMAIL);
        assertDenied(token);
        assertThat(jwtService.verify(token).userId()).isPositive(); // Cryptographic validity is not account eligibility.
    }

    @Test
    void validTokenCannotAuthenticateAfterEmailVerificationIsRevoked() throws Exception {
        String token = verifiedToken();
        jdbcTemplate.update("UPDATE users SET email_verified = FALSE WHERE email = ?", EMAIL);
        assertDenied(token);
    }

    @Test
    void changingTheStoredEmailIsReflectedWithoutTrustingTokenClaims() throws Exception {
        String token = verifiedToken();
        jdbcTemplate.update("UPDATE users SET email = 'jwt.phase2.changed@example.com' WHERE email = ?", EMAIL);
        assertThat(authenticate(token).email()).isEqualTo("jwt.phase2.changed@example.com");
    }

    @Test
    void filterIsNotAutoRegisteredAsAServletOrSecurityBean() {
        assertThat(applicationContext.getBeansOfType(JwtAuthenticationFilter.class)).isEmpty();
        assertThat(applicationContext.getBeansOfType(AuthService.class)).hasSize(1);
        assertThat(applicationContext.getBeansOfType(JwtService.class)).hasSize(1);
    }

    private String verifiedToken() {
        authService.register(registration());
        emailOutboxDispatcher.dispatchDue();
        emailVerificationService.verify(new VerifyEmailRequest(EMAIL, otp.get()));
        return authService.login(login()).token();
    }

    private AuthenticatedPrincipal authenticate(String token) throws Exception {
        var captured = new AtomicReference<AuthenticatedPrincipal>();
        var response = new MockHttpServletResponse();
        filter().doFilter(request(token), response, (request, res) -> {
            var authentication = SecurityContextHolder.getContext().getAuthentication();
            var authenticatedPrincipal = (AuthenticatedPrincipal) authentication.getPrincipal();
            assertThat(authentication.getAuthorities()).extracting("authority")
                    .containsExactly("ROLE_" + authenticatedPrincipal.role().name());
            assertThat(authentication.getCredentials()).isNull();
            captured.set(authenticatedPrincipal);
        });
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(captured.get()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        return captured.get();
    }

    private void assertDenied(String token) throws Exception {
        var response = new MockHttpServletResponse();
        filter().doFilter(request(token), response, (request, res) -> { throw new AssertionError("Controller reached"); });
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    private JwtAuthenticationFilter filter() {
        return new JwtAuthenticationFilter(jwtService, currentUserLoader, (request, response, failure) -> response.setStatus(401));
    }

    private MockHttpServletRequest request(String token) {
        var request = new MockHttpServletRequest("GET", "/fixture/protected");
        request.addHeader("Authorization", "Bearer " + token);
        return request;
    }

    private RegisterRequest registration() {
        return new RegisterRequest("Nguyễn Văn Huy Hoàng", EMAIL, "Password123", "0901234567");
    }

    private LoginRequest login() { return new LoginRequest(EMAIL, "Password123"); }
}
