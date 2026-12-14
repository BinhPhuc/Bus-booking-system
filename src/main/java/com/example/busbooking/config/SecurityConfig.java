package com.example.busbooking.config;

import com.example.busbooking.exception.handler.ApiErrorWriter;
import com.example.busbooking.filter.ApiExceptionBoundaryFilter;
import com.example.busbooking.filter.AuthRateLimitFilter;
import com.example.busbooking.filter.JwtAuthenticationFilter;
import com.example.busbooking.security.CurrentUserLoader;
import com.example.busbooking.security.JsonAccessDeniedHandler;
import com.example.busbooking.security.JsonAuthenticationEntryPoint;
import com.example.busbooking.security.JsonCorsProcessor;
import com.example.busbooking.security.JwtService;
import com.example.busbooking.security.ratelimit.AuthRequestRateLimiter;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.NullSecurityContextRepository;
import org.springframework.web.cors.*;
import org.springframework.web.filter.CorsFilter;
import java.util.*;

@Configuration
@EnableConfigurationProperties(AuthRateLimitProperties.class)
public class SecurityConfig {
    @Bean
    public AuthRequestRateLimiter authRequestRateLimiter(AuthRateLimitProperties authRateLimitProperties,
                                                         StringRedisTemplate redisTemplate) {
        return new AuthRequestRateLimiter(authRateLimitProperties, redisTemplate);
    }

    @Bean
    public SecurityFilterChain apiSecurity(
            HttpSecurity httpSecurity, JwtService jwtService, CurrentUserLoader currentUserLoader,
            ApiErrorWriter apiErrorWriter, AuthRequestRateLimiter authRequestRateLimiter,
            @Value("${springdoc.api-docs.enabled:false}") boolean docsEnabled,
            @Value("${auth.cors.allowed-origins:}") List<String> allowedOrigins) throws Exception {
        var jsonAuthenticationEntryPoint = new JsonAuthenticationEntryPoint(apiErrorWriter);
        var jsonAccessDeniedHandler = new JsonAccessDeniedHandler(apiErrorWriter);
        var jwtAuthenticationFilter = new JwtAuthenticationFilter(
                jwtService, currentUserLoader, jsonAuthenticationEntryPoint);
        var authRateLimitFilter = new AuthRateLimitFilter(authRequestRateLimiter, apiErrorWriter);
        var apiExceptionBoundaryFilter = new ApiExceptionBoundaryFilter(apiErrorWriter);
        var urlBasedCorsConfigurationSource = new UrlBasedCorsConfigurationSource();
        var corsConfiguration = new CorsConfiguration();
        var origins = allowedOrigins.stream().map(String::strip).filter(origin -> !origin.isEmpty()).toList();
        if (origins.stream().anyMatch(origin -> origin.contains("*"))) {
            throw new IllegalStateException("CORS origins must use explicit origins without wildcards");
        }
        corsConfiguration.setAllowedOrigins(origins);
        corsConfiguration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        corsConfiguration.setAllowedHeaders(List.of(
                "Authorization", "Content-Type", "Idempotency-Key", "X-Correlation-ID"));
        corsConfiguration.setExposedHeaders(List.of("Retry-After", "X-Correlation-ID"));
        corsConfiguration.setAllowCredentials(false);
        corsConfiguration.setMaxAge(600L);
        urlBasedCorsConfigurationSource.registerCorsConfiguration("/api/**", corsConfiguration);
        var corsFilter = new CorsFilter(urlBasedCorsConfigurationSource);
        corsFilter.setCorsProcessor(new JsonCorsProcessor(apiErrorWriter));

        httpSecurity.csrf(csrf -> csrf.disable())
                .cors(corsConfig -> corsConfig.disable())
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable())
                .logout(logout -> logout.disable())
                .requestCache(cache -> cache.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .securityContext(context -> context.requireExplicitSave(true)
                        .securityContextRepository(new NullSecurityContextRepository()))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(jsonAuthenticationEntryPoint)
                        .accessDeniedHandler(jsonAccessDeniedHandler))
                .authorizeHttpRequests(access -> {
                    access.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll();
                    access.requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login",
                            "/api/auth/verify-email", "/api/auth/resend-verification").permitAll();
                    access.requestMatchers(HttpMethod.GET, "/api/auth/me").hasAnyRole("USER", "ADMIN", "SUPER_ADMIN");
                    access.requestMatchers(HttpMethod.GET, "/api/trips", "/api/trips/{id}").permitAll();
                    access.requestMatchers(HttpMethod.GET, "/api/locations").permitAll();
                    access.requestMatchers(HttpMethod.GET, "/api/users/me").hasAnyRole("USER", "ADMIN", "SUPER_ADMIN");
                    access.requestMatchers(HttpMethod.PUT, "/api/users/me").hasAnyRole("USER", "ADMIN", "SUPER_ADMIN");
                    access.requestMatchers(HttpMethod.GET, "/api/users/me/bookings").hasRole("USER");
                    access.requestMatchers(HttpMethod.POST, "/api/bookings").hasRole("USER");
                    access.requestMatchers(HttpMethod.GET, "/api/bookings/{id}").hasAnyRole("USER", "ADMIN", "SUPER_ADMIN");
                    access.requestMatchers(HttpMethod.DELETE, "/api/bookings/{id}").hasAnyRole("USER", "ADMIN", "SUPER_ADMIN");
                    access.requestMatchers("/api/admin/users/{userId}/role").hasRole("SUPER_ADMIN");
                    access.requestMatchers("/api/admin/**").hasAnyRole("ADMIN", "SUPER_ADMIN");
                    if (docsEnabled) {
                        access.requestMatchers(HttpMethod.GET, "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs", "/v3/api-docs/**").permitAll();
                    }
                    access.requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**",
                            "/actuator/prometheus").permitAll();
                    access.anyRequest().denyAll();
                })
                .addFilterAt(corsFilter, CorsFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(authRateLimitFilter, JwtAuthenticationFilter.class)
                .addFilterBefore(apiExceptionBoundaryFilter, AuthRateLimitFilter.class);
        return httpSecurity.build();
    }
}
