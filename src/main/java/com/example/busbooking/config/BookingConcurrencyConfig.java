package com.example.busbooking.config;

import com.example.busbooking.api.concurrency.BookingConcurrencyLimiter;
import com.example.busbooking.api.concurrency.BookingConcurrencyProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@EnableConfigurationProperties(BookingConcurrencyProperties.class)
public class BookingConcurrencyConfig implements WebMvcConfigurer {
    private final BookingConcurrencyLimiter limiter;

    public BookingConcurrencyConfig(BookingConcurrencyLimiter limiter) {
        this.limiter = limiter;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(limiter).addPathPatterns("/api/bookings", "/api/bookings/*");
    }
}
