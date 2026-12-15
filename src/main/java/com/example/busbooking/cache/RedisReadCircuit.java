package com.example.busbooking.cache;

import com.example.busbooking.exception.ReadFallbackCapacityExceededException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.serializer.SerializationException;

import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/** One circuit and one fallback budget per backend for all caches on the same Redis. */
@Slf4j
public final class RedisReadCircuit {
    private final CircuitBreaker circuitBreaker;
    private final Semaphore semaphore;
    private final Counter fallbacks;
    private final Counter rejected;

    public RedisReadCircuit(int maxFallbacks, Duration slowCall, Duration openDuration, MeterRegistry meterRegistry) {
        if (maxFallbacks < 1) {
            throw new IllegalArgumentException("redis.read.max-fallbacks must be positive");
        }
        semaphore = new Semaphore(maxFallbacks);
        circuitBreaker = CircuitBreaker.of("redisRead", CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50)
                .slowCallDurationThreshold(slowCall)
                .slowCallRateThreshold(50)
                .waitDurationInOpenState(openDuration)
                .permittedNumberOfCallsInHalfOpenState(2)
                // A malformed entry should not disable unrelated caches.
                .ignoreExceptions(SerializationException.class)
                .build());
        circuitBreaker.getEventPublisher().onStateTransition(event ->
                log.warn("Redis read circuit: {}", event.getStateTransition()));
        fallbacks = meterRegistry.counter("cache.redis.fallback");
        rejected = meterRegistry.counter("cache.redis.fallback.rejected");
        meterRegistry.gauge("cache.redis.fallback.active", semaphore, s -> maxFallbacks - s.availablePermits());
    }

    <T> T read(Object key, Callable<T> loader, Function<Callable<T>, T> redisRead) {
        if (!circuitBreaker.tryAcquirePermission()) {
            return fallback(key, loader);
        }

        var databaseLoad = new DatabaseLoad<>(loader);
        long start = System.nanoTime();
        try {
            T result = redisRead.apply(databaseLoad);
            circuitBreaker.onSuccess(System.nanoTime() - start - databaseLoad.elapsed, TimeUnit.NANOSECONDS);
            return result;
        } catch (DataAccessException | SerializationException failure) {
            circuitBreaker.onError(System.nanoTime() - start - databaseLoad.elapsed, TimeUnit.NANOSECONDS, failure);
            // Redis can fail while storing the result or releasing a lock after the query.
            if (databaseLoad.failure != null) {
                throw new Cache.ValueRetrievalException(key, loader, databaseLoad.failure);
            }
            return databaseLoad.completed ? databaseLoad.value : fallback(key, loader);
        } catch (RuntimeException | Error failure) {
            // A rejected account or failed database query says nothing about Redis availability.
            circuitBreaker.releasePermission();
            throw failure;
        }
    }

    private <T> T fallback(Object key, Callable<T> loader) {
        if (!semaphore.tryAcquire()) {
            rejected.increment();
            // Spring retries ordinary cache exceptions by invoking the loader without the guard.
            throw new Cache.ValueRetrievalException(key, loader, new ReadFallbackCapacityExceededException());
        }
        try {
            fallbacks.increment();
            return loader.call();
        } catch (Exception failure) {
            throw new Cache.ValueRetrievalException(key, loader, failure);
        } finally {
            semaphore.release();
        }
    }

    // Synchronous cache misses run the loader inside the Redis lock. Exclude that time from slow calls.
    private static final class DatabaseLoad<T> implements Callable<T> {
        private final Callable<T> loader;
        private long elapsed;
        private boolean completed;
        private T value;
        private Exception failure;

        DatabaseLoad(Callable<T> loader) {
            this.loader = loader;
        }

        @Override
        public T call() throws Exception {
            long start = System.nanoTime();
            try {
                value = loader.call();
                completed = true;
                return value;
            } catch (Exception exception) {
                failure = exception;
                throw exception;
            } finally {
                elapsed = System.nanoTime() - start;
            }
        }
    }
}
