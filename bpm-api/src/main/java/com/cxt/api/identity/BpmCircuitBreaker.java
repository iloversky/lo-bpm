package com.cxt.api.identity;

import java.util.function.Supplier;

/**
 * B-02 轻量熔断器（按业务系统实例）。
 *
 * <p>连续失败达到阈值后打开 openDuration；到期后半开允许一次探测，成功关闭、失败重新打开。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmCircuitBreaker {

    public enum State {
        CLOSED, OPEN, HALF_OPEN
    }

    private final int failureThreshold;
    private final long openDurationMillis;
    private final Supplier<Long> clock;

    private State state = State.CLOSED;
    private int consecutiveFailures;
    private long openedAt;
    private boolean halfOpenProbeInFlight;

    public BpmCircuitBreaker(int failureThreshold, long openDurationSeconds) {
        this(failureThreshold, openDurationSeconds, new Supplier<Long>() {
            @Override
            public Long get() {
                return System.currentTimeMillis();
            }
        });
    }

    BpmCircuitBreaker(int failureThreshold, long openDurationSeconds, Supplier<Long> clock) {
        this.failureThreshold = Math.max(1, failureThreshold);
        this.openDurationMillis = Math.max(1, openDurationSeconds) * 1000L;
        this.clock = clock;
    }

    public synchronized boolean allowRequest() {
        if (state == State.CLOSED) {
            return true;
        }
        if (state == State.OPEN) {
            if (clock.get() - openedAt >= openDurationMillis) {
                state = State.HALF_OPEN;
                halfOpenProbeInFlight = true;
                return true;
            }
            return false;
        }
        if (halfOpenProbeInFlight) {
            return false;
        }
        halfOpenProbeInFlight = true;
        return true;
    }

    public synchronized void recordSuccess() {
        state = State.CLOSED;
        consecutiveFailures = 0;
        halfOpenProbeInFlight = false;
    }

    public synchronized void recordFailure() {
        if (state == State.HALF_OPEN) {
            state = State.OPEN;
            openedAt = clock.get();
            halfOpenProbeInFlight = false;
            return;
        }
        consecutiveFailures++;
        if (consecutiveFailures >= failureThreshold) {
            state = State.OPEN;
            openedAt = clock.get();
            consecutiveFailures = 0;
        }
    }

    public synchronized State getState() {
        if (state == State.OPEN && clock.get() - openedAt >= openDurationMillis) {
            return State.HALF_OPEN;
        }
        return state;
    }

    public synchronized int getConsecutiveFailures() {
        return consecutiveFailures;
    }
}