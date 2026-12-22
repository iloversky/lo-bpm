package com.cxt.api.identity;

import com.github.benmanes.caffeine.cache.Ticker;
import org.junit.Assert;
import org.junit.Test;

import java.util.concurrent.TimeUnit;

/**
 * B-02 Caffeine 缓存测试。
 */
public class BpmIdentityCacheTest {

    private static final class FakeTicker implements Ticker {
        private long nanos;

        @Override
        public long read() {
            return nanos;
        }

        private void advanceSeconds(long seconds) {
            nanos += TimeUnit.SECONDS.toNanos(seconds);
        }
    }

    @Test
    public void positiveCacheHitAndExpire() {
        FakeTicker ticker = new FakeTicker();
        BpmIdentityCache cache = new BpmIdentityCache(10, 100, 5, ticker);
        cache.putPositive("k1", "v1");
        Assert.assertEquals("v1", cache.getPositive("k1"));
        ticker.advanceSeconds(9);
        Assert.assertEquals("v1", cache.getPositive("k1"));
        ticker.advanceSeconds(2);
        Assert.assertNull(cache.getPositive("k1"));
    }

    @Test
    public void negativeCacheSeparateTtlAndClearedByPutPositive() {
        FakeTicker ticker = new FakeTicker();
        BpmIdentityCache cache = new BpmIdentityCache(10, 100, 3, ticker);
        cache.putNegative("k1");
        Assert.assertTrue(cache.isNegative("k1"));
        ticker.advanceSeconds(4);
        Assert.assertFalse(cache.isNegative("k1"));

        cache.putNegative("k2");
        cache.putPositive("k2", "ok");
        Assert.assertFalse(cache.isNegative("k2"));
        Assert.assertEquals("ok", cache.getPositive("k2"));
    }

    @Test
    public void putNegativeInvalidatesPositiveAndInvalidateAllClears() {
        FakeTicker ticker = new FakeTicker();
        BpmIdentityCache cache = new BpmIdentityCache(10, 100, 5, ticker);
        cache.putPositive("k", "v");
        cache.putNegative("k");
        Assert.assertNull(cache.getPositive("k"));
        Assert.assertTrue(cache.isNegative("k"));
        cache.putPositive("k2", "v2");
        cache.invalidateAll();
        Assert.assertNull(cache.getPositive("k2"));
        Assert.assertFalse(cache.isNegative("k"));
        Assert.assertEquals(0L, cache.estimatedSize());
    }

    @Test
    public void statsRecordHitsAndMisses() {
        FakeTicker ticker = new FakeTicker();
        BpmIdentityCache cache = new BpmIdentityCache(10, 100, 5, ticker);
        cache.getPositive("miss");
        cache.putPositive("hit", "v");
        cache.getPositive("hit");
        Assert.assertEquals(1L, cache.stats().hitCount());
        Assert.assertEquals(1L, cache.stats().missCount());
    }
}