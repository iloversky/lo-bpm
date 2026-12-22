package com.cxt.api.identity;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import com.github.benmanes.caffeine.cache.stats.CacheStats;

import java.util.concurrent.TimeUnit;

/**
 * B-02 参与者解析本地缓存（Caffeine）。
 *
 * <p>正向缓存与失败负缓存分离，分别使用独立 TTL；可按业务系统重建。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmIdentityCache {

    private final Cache<String, Object> positive;
    private final Cache<String, Boolean> negative;

    public BpmIdentityCache(long ttlSeconds, long maxSize, long negativeSeconds) {
        this(ttlSeconds, maxSize, negativeSeconds, Ticker.systemTicker());
    }

    BpmIdentityCache(long ttlSeconds, long maxSize, long negativeSeconds, Ticker ticker) {
        this.positive = Caffeine.newBuilder()
                .maximumSize(Math.max(1, maxSize))
                .expireAfterWrite(Math.max(1, ttlSeconds), TimeUnit.SECONDS)
                .ticker(ticker)
                .recordStats()
                .build();
        this.negative = Caffeine.newBuilder()
                .maximumSize(Math.max(1, maxSize))
                .expireAfterWrite(Math.max(1, negativeSeconds), TimeUnit.SECONDS)
                .ticker(ticker)
                .build();
    }

    public Object getPositive(String key) {
        return positive.getIfPresent(key);
    }

    public void putPositive(String key, Object value) {
        negative.invalidate(key);
        positive.put(key, value);
    }

    public boolean isNegative(String key) {
        return negative.getIfPresent(key) != null;
    }

    public void putNegative(String key) {
        positive.invalidate(key);
        negative.put(key, Boolean.TRUE);
    }

    public void invalidate(String key) {
        positive.invalidate(key);
        negative.invalidate(key);
    }

    public void invalidateAll() {
        positive.invalidateAll();
        negative.invalidateAll();
    }

    public long estimatedSize() {
        return positive.estimatedSize();
    }

    public CacheStats stats() {
        return positive.stats();
    }
}