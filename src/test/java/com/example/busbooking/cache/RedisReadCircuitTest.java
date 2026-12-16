package com.example.busbooking.cache;

import com.example.busbooking.exception.JwtAuthenticationException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.serializer.SerializationException;

import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

class RedisReadCircuitTest {
    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

    @Test
    void opensOnFailuresThenUsesTwoProbesToRecover() {
        var circuit = new RedisReadCircuit(1, Duration.ofSeconds(1), Duration.ofMillis(250), meterRegistry);
        for (int i = 0; i < 5; i++) {
            assertThat(circuit.read("key", () -> "db", loader -> {
                throw new RedisConnectionFailureException("offline");
            })).isEqualTo("db");
        }
        assertThat(circuit.read("key", () -> "db", loader -> "redis")).isEqualTo("db");
        await().atMost(Duration.ofSeconds(3)).until(() ->
                circuit.read("key", () -> "db", loader -> "redis").equals("redis"));
        assertThat(circuit.read("key", () -> "db", loader -> "redis")).isEqualTo("redis");
        // Two calls are enough to finish HALF_OPEN. Subsequent calls must no longer be limited to probes.
        for (int i = 0; i < 5; i++) {
            assertThat(circuit.read("key", () -> "db", loader -> "redis")).isEqualTo("redis");
        }
    }

    @Test
    void successfulButSlowReadsOpenTheCircuitWithoutDroppingTheirResults() {
        var circuit = new RedisReadCircuit(1, Duration.ofNanos(1), Duration.ofSeconds(5), meterRegistry);
        for (int i = 0; i < 5; i++) {
            assertThat(circuit.read("key", () -> "db", loader -> "redis")).isEqualTo("redis");
        }
        assertThat(circuit.read("key", () -> "db", loader -> "redis")).isEqualTo("db");
        assertThat(meterRegistry.counter("cache.redis.fallback").count()).isEqualTo(1);
    }

    @Test
    void corruptEntriesUseFallbackWithoutDisablingOtherKeys() {
        var circuit = new RedisReadCircuit(1, Duration.ofSeconds(1), Duration.ofSeconds(5), meterRegistry);
        for (int i = 0; i < 6; i++) {
            assertThat(circuit.read("bad", () -> "db", loader -> {
                throw new SerializationException("corrupt");
            })).isEqualTo("db");
        }
        assertThat(circuit.read("good", () -> "db", loader -> "redis")).isEqualTo("redis");
    }

    @Test
    void unsuccessfulPrincipalLookupsDoNotTripTheCircuitOrRetryTheQuery() {
        var circuit = new RedisReadCircuit(1, Duration.ofSeconds(1), Duration.ofSeconds(5), meterRegistry);
        var cache = new RedisReadCache(new ConcurrentMapCache("principals"), circuit);
        var attempts = new AtomicInteger();
        for (int i = 0; i < 6; i++) {
            assertThatThrownBy(() -> cache.get(42L, () -> {
                attempts.incrementAndGet();
                throw new JwtAuthenticationException();
            })).isInstanceOf(Cache.ValueRetrievalException.class).hasCauseInstanceOf(JwtAuthenticationException.class);
        }
        assertThat(attempts.get()).isEqualTo(6);
        cache.put(42L, "cached");
        assertThat(cache.get(42L, () -> "db")).isEqualTo("cached");
    }

    @Test
    void failedCacheFillOrUnlockDoesNotRunTheLoaderTwiceOrHideAnInvalidAccount() {
        var circuit = new RedisReadCircuit(1, Duration.ofSeconds(1), Duration.ofSeconds(5), meterRegistry);
        var cache = new RedisReadCache(new ConcurrentMapCache("principals") {
            @Override
            public <T> T get(Object key, Callable<T> loader) {
                try {
                    return super.get(key, loader);
                } finally {
                    throw new RedisConnectionFailureException("unlock failed");
                }
            }
        }, circuit);
        var attempts = new AtomicInteger();
        assertThat(cache.get(42L, attempts::incrementAndGet)).isEqualTo(1);
        assertThatThrownBy(() -> cache.get(43L, () -> {
            attempts.incrementAndGet();
            throw new JwtAuthenticationException();
        })).isInstanceOf(Cache.ValueRetrievalException.class).hasCauseInstanceOf(JwtAuthenticationException.class);
        assertThat(attempts.get()).isEqualTo(2);
        assertThat(meterRegistry.counter("cache.redis.fallback").count()).isZero();
    }
}
