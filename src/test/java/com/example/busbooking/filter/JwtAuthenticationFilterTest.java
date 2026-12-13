package com.example.busbooking.filter;

import com.example.busbooking.entity.RoleEntity;
import com.example.busbooking.entity.UserEntity;
import com.example.busbooking.enums.RoleName;
import com.example.busbooking.enums.UserStatus;
import com.example.busbooking.repository.UserRepository;
import com.example.busbooking.security.AuthenticatedPrincipal;
import com.example.busbooking.security.CurrentUserLoader;
import com.example.busbooking.security.JwtService;
import jakarta.servlet.*;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import java.io.IOException;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static com.example.busbooking.security.JwtTestSupport.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class JwtAuthenticationFilterTest {
    private final UserRepository userRepository = mock(UserRepository.class);
    private final CurrentUserLoader currentUserLoader = new CurrentUserLoader(userRepository);
    private final JwtService jwtService = new JwtService(properties(), CLOCK);
    private final AtomicInteger denied = new AtomicInteger();
    private final AuthenticationEntryPoint authenticationEntryPoint = (request, response, failure) -> {
        denied.incrementAndGet();
        response.setStatus(401);
    };
    private final JwtAuthenticationFilter jwtAuthenticationFilter = new JwtAuthenticationFilter(
            jwtService, currentUserLoader, authenticationEntryPoint);

    @BeforeEach
    @AfterEach
    void clearContext() { SecurityContextHolder.clearContext(); }

    @BeforeEach
    void setupUser() {
        when(userRepository.findById(42L)).thenReturn(Optional.of(new UserEntity(42L, "Hoang", "hoang@example.com",
                "hash-fixture", "0901234567", new RoleEntity(1L, RoleName.USER), UserStatus.ACTIVE, true)));
    }

    @Test
    void validMixedCaseBearerSetsIdentityWithoutCredentialsAndClearsItAfterwards() throws Exception {
        var request = request("bEaReR " + jwtService.issue(42L).value());
        jwtAuthenticationFilter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
            var authentication = SecurityContextHolder.getContext().getAuthentication();
            assertThat(authentication.isAuthenticated()).isTrue();
            assertThat(authentication.getPrincipal()).isEqualTo(new AuthenticatedPrincipal(42L, "hoang@example.com", RoleName.USER));
            assertThat(authentication.getCredentials()).isNull();
            assertThat(authentication.getAuthorities()).extracting("authority").containsExactly("ROLE_USER");
        });
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(denied).hasValue(0);
    }

    @Test
    void noHeaderOrNonBearerSchemePassesThroughWithoutAuthentication() throws Exception {
        for (String header : new String[] {null, "Basic abc", "Digest abc"}) {
            var called = new AtomicInteger();
            jwtAuthenticationFilter.doFilter(request(header), new MockHttpServletResponse(), (req, res) -> {
                called.incrementAndGet();
                assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
            });
            assertThat(called).hasValue(1);
        }
        verifyNoInteractions(userRepository);
    }

    @Test
    void malformedBearerStopsBeforeControllerAndClearsContext() throws Exception {
        for (String header : List.of("Bearer", "Bearer ", "Bearer a b", "Bearer\tabc", " Bearer abc", "Bearer bad-token")) {
            var response = new MockHttpServletResponse();
            jwtAuthenticationFilter.doFilter(request(header), response, (req, res) -> { throw new AssertionError("Controller was called"); });
            assertThat(response.getStatus()).isEqualTo(401);
            assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        }
        verifyNoInteractions(userRepository);
    }

    @Test
    void duplicateAuthorizationHeadersAreRejected() throws Exception {
        var request = request("Bearer " + jwtService.issue(42L).value());
        request.addHeader("Authorization", "Bearer " + jwtService.issue(42L).value());
        var response = new MockHttpServletResponse();
        jwtAuthenticationFilter.doFilter(request, response, (req, res) -> { throw new AssertionError("Controller was called"); });
        assertThat(response.getStatus()).isEqualTo(401);
        verifyNoInteractions(userRepository);
    }

    @Test
    void expiredTokenIsRejectedBeforeDatabaseAccess() throws Exception {
        var expiredFilter = new JwtAuthenticationFilter(
                new JwtService(properties(), Clock.fixed(NOW.plusSeconds(3600), ZoneOffset.UTC)),
                currentUserLoader, authenticationEntryPoint);
        var response = new MockHttpServletResponse();
        expiredFilter.doFilter(request("Bearer " + jwtService.issue(42L).value()), response,
                (req, res) -> { throw new AssertionError("Controller was called"); });
        assertThat(response.getStatus()).isEqualTo(401);
        verifyNoInteractions(userRepository);
    }

    @Test
    void missingUserBecomes401WithoutReachingController() throws Exception {
        when(userRepository.findById(42L)).thenReturn(Optional.empty());
        var response = new MockHttpServletResponse();
        jwtAuthenticationFilter.doFilter(request("Bearer " + jwtService.issue(42L).value()), response,
                (req, res) -> { throw new AssertionError("Controller was called"); });
        assertThat(response.getStatus()).isEqualTo(401);
    }

    @Test
    void keepsExistingAuthenticationButStillRejectsAnInvalidSuppliedBearer() throws Exception {
        var existing = UsernamePasswordAuthenticationToken.authenticated("existing", null, List.of());
        SecurityContextHolder.getContext().setAuthentication(existing);
        jwtAuthenticationFilter.doFilter(request("Bearer " + jwtService.issue(42L).value()), new MockHttpServletResponse(),
                (req, res) -> assertThat(SecurityContextHolder.getContext().getAuthentication()).isSameAs(existing));
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isSameAs(existing);
        var response = new MockHttpServletResponse();
        jwtAuthenticationFilter.doFilter(request("Bearer invalid"), response, (req, res) -> { throw new AssertionError("Controller was called"); });
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void databaseErrorsArePropagatedWithoutCallingEntryPoint() {
        when(userRepository.findById(42L)).thenThrow(new IllegalStateException("database unavailable"));
        assertThatThrownBy(() -> jwtAuthenticationFilter.doFilter(request("Bearer " + jwtService.issue(42L).value()), new MockHttpServletResponse(),
                (req, res) -> { throw new AssertionError("Controller was called"); }))
                .isInstanceOf(IllegalStateException.class).hasMessage("database unavailable");
        assertThat(denied).hasValue(0);
    }

    @Test
    void downstreamExceptionsArePropagatedAndOwnedContextIsCleared() {
        for (Exception failure : List.of(new ServletException("controller failed"),
                new IOException("connection failed"), new IllegalStateException("downstream failed"))) {
            assertThatThrownBy(() -> jwtAuthenticationFilter.doFilter(request("Bearer " + jwtService.issue(42L).value()), new MockHttpServletResponse(),
                    (req, res) -> {
                        if (failure instanceof ServletException servlet) { throw servlet; }
                        if (failure instanceof IOException io) { throw io; }
                        throw (RuntimeException) failure;
                    })).isSameAs(failure);
            assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        }
        assertThat(denied).hasValue(0);
    }

    @Test
    void nestedInvocationOnTheSameRequestDoesNotAuthenticateTwice() throws Exception {
        var request = request("Bearer " + jwtService.issue(42L).value());
        var response = new MockHttpServletResponse();
        jwtAuthenticationFilter.doFilter(request, response, (req, res) -> jwtAuthenticationFilter.doFilter(req, res, (nestedReq, nestedRes) -> {
            assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        }));
        verify(userRepository, times(1)).findById(42L);
    }

    private MockHttpServletRequest request(String header) {
        var request = new MockHttpServletRequest("GET", "/fixture/protected");
        if (header != null) { request.addHeader("Authorization", header); }
        return request;
    }
}
