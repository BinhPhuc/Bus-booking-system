package com.example.busbooking.integration;

import com.example.busbooking.cache.PrincipalCache;
import com.example.busbooking.enums.RoleName;
import com.example.busbooking.exception.JwtAuthenticationException;
import com.example.busbooking.security.AuthenticatedPrincipal;
import com.example.busbooking.security.CurrentUserLoader;
import com.example.busbooking.service.RoleManagementService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// The test profile turns the cache off; this class turns it back on.
@SpringBootTest(properties = "auth.principal-cache.ttl=60s")
@ActiveProfiles("test")
class PrincipalCacheIntegrationTest {
    private static final String KEY_PREFIX = "busbooking:auth:principal:v1:";

    @Autowired CurrentUserLoader loader;
    @Autowired PrincipalCache cache;
    @Autowired RoleManagementService roleChanges;
    @Autowired JdbcTemplate jdbc;
    @Autowired StringRedisTemplate redis;
    @Autowired TransactionTemplate transactions;
    String suffix;
    Long root;
    Long user;

    @BeforeEach void seedUsers() {
        suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        root = insertUser("SUPER_ADMIN", "root");
        user = insertUser("USER", "user");
    }

    @AfterEach void cleanup() {
        jdbc.update("DELETE FROM users WHERE id IN (?, ?)", root, user);
        redis.delete(List.of(KEY_PREFIX + root, KEY_PREFIX + user));
    }

    @Test void identityIsReusedFromRedisUntilItExpires() {
        assertThat(loader.loadById(user).role()).isEqualTo(RoleName.USER);
        jdbc.update("UPDATE users SET role_id = (SELECT id FROM roles WHERE name = 'ADMIN') WHERE id = ?", user);

        AuthenticatedPrincipal cached = loader.loadById(user);
        assertThat(cached.role()).isEqualTo(RoleName.USER);
        assertThat(cached.userId()).isEqualTo(user);
        assertThat(cached.email()).isEqualTo("user" + suffix + "@principal-cache.test");
        assertThat(redis.getExpire(KEY_PREFIX + user, TimeUnit.SECONDS)).isBetween(1L, 60L);

        redis.expire(KEY_PREFIX + user, Duration.ZERO);
        assertThat(loader.loadById(user).role()).isEqualTo(RoleName.ADMIN);
    }

    @Test void roleChangeIsVisibleOnTheNextRequest() {
        assertThat(loader.loadById(user).role()).isEqualTo(RoleName.USER);
        roleChanges.changeRole(root, user, RoleName.ADMIN);
        assertThat(loader.loadById(user).role()).isEqualTo(RoleName.ADMIN);
        roleChanges.changeRole(root, user, RoleName.USER);
        assertThat(loader.loadById(user).role()).isEqualTo(RoleName.USER);
    }

    @Test void rolledBackRoleChangeLeavesCachedPrincipalIntact() {
        loader.loadById(user);
        String key = KEY_PREFIX + user;
        String original = redis.opsForValue().get(key);
        assertThat(original).isNotNull();

        transactions.executeWithoutResult(transaction -> {
            roleChanges.changeRole(root, user, RoleName.ADMIN);
            assertThat(redis.opsForValue().get(key)).isEqualTo(original);
            transaction.setRollbackOnly();
        });
        assertThat(redis.opsForValue().get(key)).isEqualTo(original);
    }

    @Test void rejectedAccountIsNeverCached() {
        jdbc.update("UPDATE users SET status = 'INACTIVE' WHERE id = ?", user);
        assertThatThrownBy(() -> loader.loadById(user)).isInstanceOf(JwtAuthenticationException.class);
        assertThat(redis.hasKey(KEY_PREFIX + user)).isFalse();
        jdbc.update("UPDATE users SET status = 'ACTIVE' WHERE id = ?", user);
        assertThat(loader.loadById(user).role()).isEqualTo(RoleName.USER);
    }

    @Test void evictionPreventsAnOlderReadFromRestoringTheCache() {
        var stale = new AuthenticatedPrincipal(user, "stale@principal-cache.test", RoleName.ADMIN);
        var current = new AuthenticatedPrincipal(user, "current@principal-cache.test", RoleName.USER);
        assertThat(cache.get(user, () -> {
            cache.evictAfterCommit(user);
            return stale;
        })).isEqualTo(stale);
        assertThat(cache.get(user, () -> current)).isEqualTo(current);
        assertThat(cache.get(user, () -> stale)).isEqualTo(current);
    }

    private Long insertUser(String role, String prefix) {
        return jdbc.queryForObject("""
                INSERT INTO users(full_name,email,password,phone,role_id,status,email_verified)
                VALUES ('Test', ?, 'test-hash', '0901234567',
                        (SELECT id FROM roles WHERE name = ?), 'ACTIVE', true) RETURNING id
                """, Long.class, prefix + suffix + "@principal-cache.test", role);
    }
}
