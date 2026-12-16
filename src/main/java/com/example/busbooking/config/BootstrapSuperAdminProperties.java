package com.example.busbooking.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "auth.bootstrap-super-admin")
@Getter
@Setter
public class BootstrapSuperAdminProperties {
    private boolean enabled;
    private String email;
    private String password;
    private String fullName;
    private String phone;

    @Override public String toString() { return "BootstrapSuperAdminProperties[REDACTED]"; }
}
