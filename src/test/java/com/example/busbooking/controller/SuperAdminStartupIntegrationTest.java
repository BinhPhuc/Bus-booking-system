package com.example.busbooking.controller;

import com.example.busbooking.enums.RoleName;
import com.example.busbooking.notification.SmtpEmailVerificationSender;
import com.example.busbooking.repository.UserRepository;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "auth.bootstrap-super-admin.enabled=true",
        "auth.bootstrap-super-admin.email=startup.phase4.root@example.com",
        "auth.bootstrap-super-admin.password=StartupPassword123",
        "auth.bootstrap-super-admin.full-name=Root",
        "auth.bootstrap-super-admin.phone=0901234567"})
@ActiveProfiles("test")
@AutoConfigureMockMvc
class SuperAdminStartupIntegrationTest {
    @Autowired UserRepository userRepository;
    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired com.example.busbooking.service.EmailOutboxDispatcher emailOutboxDispatcher;
    @MockitoBean SmtpEmailVerificationSender smtpEmailVerificationSender;

    @AfterEach
    void cleanup() { jdbcTemplate.update("DELETE FROM users WHERE email = 'startup.phase4.root@example.com'"); }

    @Test
    void explicitStartupCreatesTheOnlyRootAndStillRequiresTheEmailOtp() throws Exception {
        var root = userRepository.findByRoleName(RoleName.SUPER_ADMIN).orElseThrow();
        assertThat(root.getEmail()).isEqualTo("startup.phase4.root@example.com");
        assertThat(root.getRole().getName()).isEqualTo(RoleName.SUPER_ADMIN);
        assertThat(root.isEmailVerified()).isFalse();
        emailOutboxDispatcher.dispatchDue();
        var code = ArgumentCaptor.forClass(String.class);
        verify(smtpEmailVerificationSender).send(eq(root.getEmail()), code.capture(), any());
        byte[] login = objectMapper.writeValueAsBytes(Map.of("email", root.getEmail(), "password", "StartupPassword123"));
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(login))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/verify-email").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(Map.of("email", root.getEmail(), "code", code.getValue()))))
                .andExpect(status().isNoContent());
        var response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(login))
                .andExpect(status().isOk()).andExpect(jsonPath("$.user.role").value("SUPER_ADMIN")).andReturn();
        String token = objectMapper.readTree(response.getResponse().getContentAsString()).get("token").asString();
        mockMvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("SUPER_ADMIN"));
    }
}
