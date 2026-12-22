package com.cxt.security;

import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Q-12 登录失败限流：按 账号+IP 计失败次数，窗口内达到阈值后锁定一段时间。
 */
@Component
public class LoginAttemptService {

    static final int MAX_ATTEMPTS = 5;
    static final long WINDOW_MILLIS = 10 * 60 * 1000L;
    static final long LOCK_MILLIS = 15 * 60 * 1000L;

    private static final class Attempt {
        int failures;
        long windowStart;
        long lockedUntil;
    }

    private final ConcurrentHashMap<String, Attempt> attempts = new ConcurrentHashMap<String, Attempt>();

    public boolean isBlocked(String username, String clientIp) {
        Attempt a = attempts.get(key(username, clientIp));
        if (a == null) {
            return false;
        }
        synchronized (a) {
            long now = System.currentTimeMillis();
            if (a.lockedUntil > now) {
                return true;
            }
            if (a.lockedUntil > 0 && a.lockedUntil <= now) {
                attempts.remove(key(username, clientIp), a);
            }
            return false;
        }
    }

    public void recordFailure(String username, String clientIp) {
        String key = key(username, clientIp);
        Attempt a = attempts.computeIfAbsent(key, k -> new Attempt());
        synchronized (a) {
            long now = System.currentTimeMillis();
            if (a.windowStart == 0 || now - a.windowStart > WINDOW_MILLIS) {
                a.failures = 0;
                a.windowStart = now;
            }
            a.failures++;
            if (a.failures >= MAX_ATTEMPTS) {
                a.lockedUntil = now + LOCK_MILLIS;
            }
        }
    }

    public void reset(String username, String clientIp) {
        attempts.remove(key(username, clientIp));
    }

    private static String key(String username, String clientIp) {
        return (username == null ? "" : username.trim().toLowerCase()) + "|" + (clientIp == null ? "" : clientIp);
    }
}