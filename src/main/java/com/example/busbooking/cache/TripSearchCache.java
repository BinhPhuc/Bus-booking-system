package com.example.busbooking.cache;

import com.example.busbooking.dto.common.PageResponse;
import com.example.busbooking.dto.trip.response.TripResponse;
import org.springframework.cache.Cache;

import java.util.concurrent.Callable;

public final class TripSearchCache extends RedisReadCache {
    private final CachePolicy cachePolicy;

    public TripSearchCache(Cache cache, RedisReadCircuit redisReadCircuit, CachePolicy cachePolicy) {
        super(cache, redisReadCircuit);
        this.cachePolicy = cachePolicy;
    }

    // Spring does not support "unless" with sync=true. Keep the non-locking GET and atomic putIfAbsent.
    @Override
    @SuppressWarnings("unchecked")
    protected <T> T read(Object key, Callable<T> loader) {
        ValueWrapper cached = get(key);
        if (cached != null) {
            return (T) cached.get();
        }
        T result;
        try {
            result = loader.call();
        } catch (Exception failure) {
            throw new ValueRetrievalException(key, loader, failure);
        }
        if (!cachePolicy.hasImminentDeparture((PageResponse<TripResponse>) result)) {
            put(key, result);
        }
        return result;
    }
}
