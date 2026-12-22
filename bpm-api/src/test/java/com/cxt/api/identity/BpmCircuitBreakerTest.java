package com.cxt.api.identity;

import org.junit.Assert;
import org.junit.Test;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * B-02 熔断器测试。
 */
public class BpmCircuitBreakerTest {

    @Test
    public void opensAfterThresholdAndAllowsSingleHalfOpenProbe() {
        final AtomicLong now = new AtomicLong(1000000L);
        Supplier<Long> clock = new Supplier<Long>() {
            @Override
            public Long get() {
                return now.get();
            }
        };
        BpmCircuitBreaker breaker = new BpmCircuitBreaker(2, 30, clock);
        Assert.assertEquals(BpmCircuitBreaker.State.CLOSED, breaker.getState());
        Assert.assertTrue(breaker.allowRequest());
        breaker.recordFailure();
        Assert.assertEquals(BpmCircuitBreaker.State.CLOSED, breaker.getState());
        breaker.recordFailure();
        Assert.assertEquals(BpmCircuitBreaker.State.OPEN, breaker.getState());
        Assert.assertFalse(breaker.allowRequest());

        now.addAndGet(30_000L);
        Assert.assertEquals(BpmCircuitBreaker.State.HALF_OPEN, breaker.getState());
        Assert.assertTrue(breaker.allowRequest());
        Assert.assertFalse(breaker.allowRequest());
        breaker.recordSuccess();
        Assert.assertEquals(BpmCircuitBreaker.State.CLOSED, breaker.getState());
        Assert.assertTrue(breaker.allowRequest());
    }

    @Test
    public void halfOpenFailureReopensBreaker() {
        final AtomicLong now = new AtomicLong(0L);
        BpmCircuitBreaker breaker = new BpmCircuitBreaker(1, 10, new Supplier<Long>() {
            @Override
            public Long get() {
                return now.get();
            }
        });
        breaker.recordFailure();
        Assert.assertEquals(BpmCircuitBreaker.State.OPEN, breaker.getState());
        now.addAndGet(10_000L);
        Assert.assertTrue(breaker.allowRequest());
        breaker.recordFailure();
        Assert.assertEquals(BpmCircuitBreaker.State.OPEN, breaker.getState());
        Assert.assertFalse(breaker.allowRequest());
        now.addAndGet(9_999L);
        Assert.assertFalse(breaker.allowRequest());
        now.addAndGet(1L);
        Assert.assertTrue(breaker.allowRequest());
    }

    @Test
    public void successResetsConsecutiveFailures() {
        final AtomicLong now = new AtomicLong(0L);
        BpmCircuitBreaker breaker = new BpmCircuitBreaker(2, 10, new Supplier<Long>() {
            @Override
            public Long get() {
                return now.get();
            }
        });
        breaker.recordFailure();
        breaker.recordSuccess();
        breaker.recordFailure();
        Assert.assertEquals(BpmCircuitBreaker.State.CLOSED, breaker.getState());
        Assert.assertEquals(1, breaker.getConsecutiveFailures());
    }
}