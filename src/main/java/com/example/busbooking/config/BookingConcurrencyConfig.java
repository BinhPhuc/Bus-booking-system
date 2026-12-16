package com.example.busbooking.config;

import com.example.busbooking.filter.BookingConcurrencyLimiter;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@EnableConfigurationProperties(BookingConcurrencyProperties.class)
@RequiredArgsConstructor
public class BookingConcurrencyConfig implements WebMvcConfigurer {
    private final BookingConcurrencyLimiter bookingConcurrencyLimiter;

    @Override
    public void addInterceptors(InterceptorRegistry interceptorRegistry) {
        interceptorRegistry.addInterceptor(bookingConcurrencyLimiter)
                .addPathPatterns("/api/bookings", "/api/bookings/*");
    }
}
