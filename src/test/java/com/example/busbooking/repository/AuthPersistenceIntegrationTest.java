package com.example.busbooking.repository;

import com.example.busbooking.entity.RoleEntity;
import com.example.busbooking.entity.UserEntity;
import com.example.busbooking.enums.RoleName;
import com.example.busbooking.enums.UserStatus;
import com.example.busbooking.exception.DuplicateEmailException;
import com.example.busbooking.service.EmailVerificationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class AuthPersistenceIntegrationTest {
    private static final String EMAIL = "day1.user@example.com";
    private static final String HASH_FIXTURE = "test-only-hash-placeholder";

    @Autowired private UserRepository userRepository;
    @Autowired private EmailVerificationService emailVerificationService;
    @Autowired private RoleRepository roleRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    @AfterEach
    void cleanFixtures() {
        jdbcTemplate.update("DELETE FROM users WHERE email LIKE 'day1.%@example.com'");
    }

    @Test
    void seedsTheThreeSupportedRoles() {
        assertThat(roleRepository.findByName(RoleName.USER)).isPresent();
        assertThat(roleRepository.findByName(RoleName.ADMIN)).isPresent();
        assertThat(roleRepository.findByName(RoleName.SUPER_ADMIN)).isPresent();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM roles", Long.class)).isEqualTo(3L);
    }

    @Test
    void savesNormalizedEmailAndLoadsRoleOutsideTheRepositoryTransaction() {
        UserEntity saved = userRepository.save(newUser(null, " Day1.User@Example.COM ", UserStatus.ACTIVE));
        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getEmail()).isEqualTo(EMAIL);
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
        assertThat(saved.getPasswordHash()).isEqualTo(HASH_FIXTURE);
        assertThat(saved.toString()).doesNotContain(HASH_FIXTURE);

        UserEntity loaded = userRepository.findById(saved.getId()).orElseThrow();
        assertThat(loaded.getRole().getName()).isEqualTo(RoleName.USER);
        assertThat(loaded.getRole().getId()).isNotNull();
        assertThat(userRepository.findByEmail(" DAY1.USER@EXAMPLE.COM ")).isPresent();
        assertThat(userRepository.existsByEmail(" DAY1.USER@EXAMPLE.COM ")).isTrue();
        assertThat(userRepository.findByEmail("day1.missing@example.com")).isEmpty();
    }

    @Test
    void rejectsDuplicateEmailAfterNormalization() {
        userRepository.save(newUser(null, EMAIL, UserStatus.ACTIVE));
        assertThatThrownBy(() -> emailVerificationService.register(newUser(null, " DAY1.USER@EXAMPLE.COM ", UserStatus.ACTIVE)))
                .isInstanceOf(DuplicateEmailException.class)
                .hasMessage("Email is already registered");
    }

    @Test
    void registrationDoesNotTranslateForeignKeyFailuresIntoDuplicateEmail() {
        UserEntity invalid = new UserEntity(null, "Day One", EMAIL, HASH_FIXTURE, "0901234567",
                new RoleEntity(-1L, RoleName.USER), UserStatus.ACTIVE, false);
        assertThatThrownBy(() -> emailVerificationService.register(invalid))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("fk_users_role");
    }

    @Test
    void registrationDoesNotTranslateCheckFailuresIntoDuplicateEmail() {
        UserEntity invalid = new UserEntity(null, " ", EMAIL, HASH_FIXTURE, "0901234567",
                roleRepository.findByName(RoleName.USER).orElseThrow(), UserStatus.ACTIVE, false);
        assertThatThrownBy(() -> emailVerificationService.register(invalid))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("ck_users_full_name");
    }

    @Test
    void databaseRejectsUnnormalizedEmailWrittenDirectly() {
        assertRejected("Day1.User@Example.COM", roleId(), "ACTIVE", "ck_users_email_normalized");
        assertRejected(" day1.user@example.com ", roleId(), "ACTIVE", "ck_users_email_normalized");
    }

    @Test
    void databaseRejectsUnknownRole() {
        assertRejected(EMAIL, -1L, "ACTIVE", "fk_users_role");
    }

    @Test
    void databaseRejectsUnknownStatus() {
        assertRejected(EMAIL, roleId(), "DISABLED", "ck_users_status");
    }

    @Test
    void databaseRequiresAUserName() {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO users (full_name, email, password, phone, role_id)
                VALUES (' ', ?, ?, '0901234567', ?)
                """, EMAIL, HASH_FIXTURE, roleId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("ck_users_full_name");
    }

    @Test
    void databaseRequiresARole() {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO users (full_name, email, password, phone)
                VALUES ('Day One', ?, ?, '0901234567')
                """, EMAIL, HASH_FIXTURE))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseDefaultsNewUsersToActive() {
        jdbcTemplate.update("""
                INSERT INTO users (full_name, email, password, phone, role_id)
                VALUES ('Day One', ?, ?, '0901234567', ?)
                """, EMAIL, HASH_FIXTURE, roleId());
        assertThat(userRepository.findByEmail(EMAIL).orElseThrow().getStatus()).isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void databaseOwnsTimestampsForDirectSqlUpdates() {
        jdbcTemplate.update("""
                INSERT INTO users (full_name, email, password, phone, role_id, created_at, updated_at)
                VALUES ('Day One', ?, ?, '0901234567', ?, '2020-01-01T00:00:00Z', '2020-01-01T00:00:00Z')
                """, EMAIL, HASH_FIXTURE, roleId());
        jdbcTemplate.update("UPDATE users SET full_name = 'Updated', created_at = CURRENT_TIMESTAMP WHERE email = ?", EMAIL);
        UserEntity updated = userRepository.findByEmail(EMAIL).orElseThrow();
        assertThat(updated.getCreatedAt()).isEqualTo(Instant.parse("2020-01-01T00:00:00Z"));
        assertThat(updated.getUpdatedAt()).isAfter(updated.getCreatedAt());
    }

    @Test
    void updatingUserPreservesCreationTimeAndPersistsStatus() {
        UserEntity saved = userRepository.save(newUser(null, EMAIL, UserStatus.ACTIVE));
        UserEntity updated = userRepository.save(newUser(saved.getId(), EMAIL, UserStatus.INACTIVE));
        assertThat(updated.getCreatedAt()).isEqualTo(saved.getCreatedAt());
        assertThat(updated.getUpdatedAt()).isAfterOrEqualTo(saved.getUpdatedAt());
        assertThat(userRepository.findById(saved.getId()).orElseThrow().getStatus()).isEqualTo(UserStatus.INACTIVE);
    }

    private UserEntity newUser(Long id, String email, UserStatus status) {
        RoleEntity roleEntity = roleRepository.findByName(RoleName.USER).orElseThrow();
        return new UserEntity(id, "Nguyễn Văn Huy Hoàng", email, HASH_FIXTURE, "0901234567",
                roleEntity, status, false);
    }

    private Long roleId() {
        return roleRepository.findByName(RoleName.USER).orElseThrow().getId();
    }

    private void assertRejected(String email, Long roleId, String status, String constraint) {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO users (full_name, email, password, phone, role_id, status)
                VALUES ('Day One', ?, ?, '0901234567', ?, ?)
                """, email, HASH_FIXTURE, roleId, status))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining(constraint);
    }
}
