package com.example.busbooking.config;

import com.example.busbooking.cache.PrincipalCache;
import com.example.busbooking.repository.UserRepository;
import com.example.busbooking.security.CurrentUserLoader;
import com.example.busbooking.security.JwtService;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.time.Clock;

@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class AuthConfig {
    @Bean
    public JwtService jwtService(JwtProperties properties, Clock clock) {
        return new JwtService(properties, clock);
    }

    @Bean
    public CurrentUserLoader currentUserLoader(UserRepository users, PrincipalCache cache) {
        return new CurrentUserLoader(users, cache);
    }
}
