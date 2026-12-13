package com.example.busbooking.integration;

import com.example.busbooking.enums.RoleName;
import com.example.busbooking.exception.JwtAuthenticationException;
import com.example.busbooking.security.AuthenticatedPrincipal;
import com.example.busbooking.security.CurrentUserLoader;
import com.example.busbooking.service.RoleManagementService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

// The test profile turns the cache off; this class turns it back on.
@SpringBootTest(properties = "auth.principal-cache.ttl=60s")
@ActiveProfiles("test")
class PrincipalCacheIntegrationTest {
    private static final String KEY_PREFIX = "busbooking:auth:principal:v2:";

    @Autowired CurrentUserLoader currentUserLoader;
    @Autowired @Qualifier("principalRedisCacheManager") CacheManager cacheManager;
    @Autowired RoleManagementService roleManagementService;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired StringRedisTemplate stringRedisTemplate;
    @Autowired TransactionTemplate transactionTemplate;
    String suffix;
    Long root;
    Long user;

    @BeforeEach void seedUsers() {
        suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        root = insertUser("SUPER_ADMIN", "root");
        user = insertUser("USER", "user");
    }

    @AfterEach void cleanup() {
        jdbcTemplate.update("DELETE FROM users WHERE id IN (?, ?)", root, user);
        stringRedisTemplate.delete(List.of(KEY_PREFIX + root, KEY_PREFIX + user));
    }

    @Test void identityIsReusedFromRedisUntilItExpires() {
        assertThat(currentUserLoader.loadById(user).role()).isEqualTo(RoleName.USER);
        jdbcTemplate.update("UPDATE users SET role_id = (SELECT id FROM roles WHERE name = 'ADMIN') WHERE id = ?", user);

        AuthenticatedPrincipal cached = currentUserLoader.loadById(user);
        assertThat(cached.role()).isEqualTo(RoleName.USER);
        assertThat(cached.userId()).isEqualTo(user);
        assertThat(cached.email()).isEqualTo("user" + suffix + "@principal-cache.test");
        assertThat(stringRedisTemplate.getExpire(KEY_PREFIX + user, TimeUnit.SECONDS)).isBetween(1L, 60L);

        stringRedisTemplate.expire(KEY_PREFIX + user, Duration.ZERO);
        assertThat(currentUserLoader.loadById(user).role()).isEqualTo(RoleName.ADMIN);
    }

    @Test void roleChangeIsVisibleOnTheNextRequest() {
        assertThat(currentUserLoader.loadById(user).role()).isEqualTo(RoleName.USER);
        roleManagementService.changeRole(root, user, RoleName.ADMIN);
        assertThat(currentUserLoader.loadById(user).role()).isEqualTo(RoleName.ADMIN);
        roleManagementService.changeRole(root, user, RoleName.USER);
        assertThat(currentUserLoader.loadById(user).role()).isEqualTo(RoleName.USER);
    }

    @Test void rolledBackRoleChangeLeavesCachedPrincipalIntact() {
        currentUserLoader.loadById(user);
        String key = KEY_PREFIX + user;
        String original = stringRedisTemplate.opsForValue().get(key);
        assertThat(original).isNotNull();

        transactionTemplate.executeWithoutResult(transaction -> {
            roleManagementService.changeRole(root, user, RoleName.ADMIN);
            assertThat(stringRedisTemplate.opsForValue().get(key)).isEqualTo(original);
            transaction.setRollbackOnly();
        });
        assertThat(stringRedisTemplate.opsForValue().get(key)).isEqualTo(original);
    }

    @Test void rejectedAccountIsNeverCached() {
        jdbcTemplate.update("UPDATE users SET status = 'INACTIVE' WHERE id = ?", user);
        assertThatThrownBy(() -> currentUserLoader.loadById(user)).isInstanceOf(JwtAuthenticationException.class);
        assertThat(stringRedisTemplate.hasKey(KEY_PREFIX + user)).isFalse();
        jdbcTemplate.update("UPDATE users SET status = 'ACTIVE' WHERE id = ?", user);
        assertThat(currentUserLoader.loadById(user).role()).isEqualTo(RoleName.USER);
    }

    @Test void evictionPreventsAnOlderReadFromRestoringTheCache() throws Exception {
        roleManagementService.changeRole(root, user, RoleName.ADMIN);
        var stale = new AuthenticatedPrincipal(user, "stale@principal-cache.test", RoleName.ADMIN);
        var cache = cacheManager.getCache("principals");
        var loading = new CountDownLatch(1);
        try (var pool = Executors.newSingleThreadExecutor()) {
            var reader = pool.submit(() -> cache.get(user, () -> {
                loading.countDown();
                // Finish the old read only once the demotion has committed.
                await().atMost(5, TimeUnit.SECONDS).untilAsserted(() ->
                        assertThat(jdbcTemplate.queryForObject("""
                                SELECT r.name FROM users u JOIN roles r ON u.role_id = r.id WHERE u.id = ?
                                """, String.class, user)).isEqualTo("USER"));
                return stale;
            }));
            assertThat(loading.await(5, TimeUnit.SECONDS)).isTrue();
            // Another account must still be able to authenticate during this cache miss.
            assertThat(currentUserLoader.loadById(root).role()).isEqualTo(RoleName.SUPER_ADMIN);
            roleManagementService.changeRole(root, user, RoleName.USER);
            assertThat(reader.get(5, TimeUnit.SECONDS)).isEqualTo(stale);
            assertThat(currentUserLoader.loadById(user).role()).isEqualTo(RoleName.USER);
        }
    }

    private Long insertUser(String role, String prefix) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO users(full_name,email,password,phone,role_id,status,email_verified)
                VALUES ('Test', ?, 'test-hash', '0901234567',
                        (SELECT id FROM roles WHERE name = ?), 'ACTIVE', true) RETURNING id
                """, Long.class, prefix + suffix + "@principal-cache.test", role);
    }
}
