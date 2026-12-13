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
    public ApplicationRunner superAdminBootstrapRunner(BootstrapSuperAdminProperties bootstrapSuperAdminProperties,
            BootstrapSuperAdminService bootstrapSuperAdminService) {
        return arguments -> {
            if (!bootstrapSuperAdminProperties.isEnabled()) { return; }
            var result = bootstrapSuperAdminService.bootstrap(new RegisterRequest(
                    bootstrapSuperAdminProperties.getFullName(), bootstrapSuperAdminProperties.getEmail(),
                    bootstrapSuperAdminProperties.getPassword(), bootstrapSuperAdminProperties.getPhone()));
            LoggerFactory.getLogger(UserConfig.class)
                    .info("Super admin bootstrap completed: {}. Email verification is required before login", result);
        };
    }
}
