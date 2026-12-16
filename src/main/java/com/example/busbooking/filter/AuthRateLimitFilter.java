package com.example.busbooking.filter;

import com.example.busbooking.exception.handler.ApiErrorWriter;
import com.example.busbooking.security.ratelimit.AuthRequestRateLimiter;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.List;

@Slf4j
@RequiredArgsConstructor
public final class AuthRateLimitFilter extends OncePerRequestFilter {
    private static final String UNAVAILABLE_RETRY_AFTER_SECONDS = "5";
    private static final List<Endpoint> ENDPOINTS = List.of("register", "login", "verify-email", "resend-verification")
            .stream().map(name -> {
                String path = "/api/auth/" + name;
                return new Endpoint(path, PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, path));
            }).toList();
    private final AuthRequestRateLimiter authRequestRateLimiter;
    private final ApiErrorWriter apiErrorWriter;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        for (Endpoint endpoint : ENDPOINTS) {
            if (!endpoint.matcher().matches(request)) { continue; }
            // Never read X-Forwarded-For here. Behind nginx, server.forward-headers-strategy=native
            // makes the remote address the real client; a directly exposed backend keeps the socket address.
            AuthRequestRateLimiter.Decision decision;
            try {
                decision = authRequestRateLimiter.consume(request.getRemoteAddr(), endpoint.path());
            } catch (DataAccessException | CallNotPermittedException failure) {
                // Fail closed: letting requests through, or counting per instance, would loosen the limit.
                // An open circuit is expected here and already logged once, on the state change.
                if (failure instanceof DataAccessException) {
                    log.warn("Rate limiter unavailable: {}", failure.getClass().getSimpleName());
                }
                response.setHeader(HttpHeaders.RETRY_AFTER, UNAVAILABLE_RETRY_AFTER_SECONDS);
                apiErrorWriter.write(request, response, 503, "RATE_LIMITER_UNAVAILABLE",
                        "Service temporarily unavailable; please try again");
                return;
            }
            if (!decision.allowed()) {
                response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(decision.retryAfterSeconds()));
                apiErrorWriter.write(request, response, 429, "RATE_LIMITED",
                        "Too many requests; please try again later");
                return;
            }
            break;
        }
        chain.doFilter(request, response);
    }

    private record Endpoint(String path, RequestMatcher matcher) { }
}
