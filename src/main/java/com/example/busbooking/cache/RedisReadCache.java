package com.example.busbooking.cache;

import org.springframework.cache.Cache;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;

import java.util.concurrent.Callable;

/** Guard @Cacheable(sync = true) reads while leaving after-commit invalidations independent. */
public class RedisReadCache extends TransactionAwareCacheDecorator {
    private final RedisReadCircuit redisReadCircuit;

    public RedisReadCache(Cache cache, RedisReadCircuit redisReadCircuit) {
        super(cache);
        this.redisReadCircuit = redisReadCircuit;
    }

    @Override
    public final <T> T get(Object key, Callable<T> loader) {
        return redisReadCircuit.read(key, loader, databaseLoad -> read(key, databaseLoad));
    }

    protected <T> T read(Object key, Callable<T> loader) {
        return super.get(key, loader);
    }
}
