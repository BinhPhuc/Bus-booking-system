package com.example.busbooking.config;

import com.example.busbooking.dto.auth.request.RegisterRequest;
import com.example.busbooking.service.BootstrapSuperAdminService;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;

@Configuration
@EnableConfigurationProperties(BootstrapSuperAdminProperties.class)
public class UserConfig {
    @Bean
    public ApplicationRunner superAdminBootstrapRunner(BootstrapSuperAdminProperties properties,
            BootstrapSuperAdminService service) {
        return arguments -> {
            if (!properties.isEnabled()) { return; }
            var result = service.bootstrap(new RegisterRequest(properties.getFullName(), properties.getEmail(),
                    properties.getPassword(), properties.getPhone()));
            LoggerFactory.getLogger(UserConfig.class)
                    .info("Super admin bootstrap completed: {}. Email verification is required before login", result);
        };
    }
}
