package com.example.busbooking.config;

import com.example.busbooking.dto.auth.request.RegisterRequest;
import com.example.busbooking.service.BootstrapSuperAdminService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class BootstrapSuperAdminConfigTest {
    private final UserConfig userConfig = new UserConfig();
    private final BootstrapSuperAdminService bootstrapSuperAdminService = mock(BootstrapSuperAdminService.class);

    @Test
    void disabledBootstrapDoesNothingAndNeedsNoCredentials() throws Exception {
        var bootstrapSuperAdminProperties = new BootstrapSuperAdminProperties();
        userConfig.superAdminBootstrapRunner(bootstrapSuperAdminProperties, bootstrapSuperAdminService)
                .run(new DefaultApplicationArguments());
        verifyNoInteractions(bootstrapSuperAdminService);
    }

    @Test
    void enabledBootstrapRunsWithoutAnyProfileAndPropertiesNeverPrintPassword() throws Exception {
        var bootstrapSuperAdminProperties = new BootstrapSuperAdminProperties();
        bootstrapSuperAdminProperties.setEnabled(true);
        bootstrapSuperAdminProperties.setEmail("root@example.com");
        bootstrapSuperAdminProperties.setFullName("Root");
        bootstrapSuperAdminProperties.setPhone("0901234567");
        bootstrapSuperAdminProperties.setPassword("SecretPassword123");
        when(bootstrapSuperAdminService.bootstrap(any())).thenReturn(BootstrapSuperAdminService.Result.CREATED_VERIFICATION_SENT);
        userConfig.superAdminBootstrapRunner(bootstrapSuperAdminProperties, bootstrapSuperAdminService)
                .run(new DefaultApplicationArguments());
        verify(bootstrapSuperAdminService).bootstrap(new RegisterRequest("Root", "root@example.com", "SecretPassword123", "0901234567"));
        assertThat(bootstrapSuperAdminProperties.toString()).doesNotContain("SecretPassword123");
    }
}
