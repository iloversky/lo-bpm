package com.cxt.api.auth;

import com.cxt.api.config.BpmConfigCenterService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 四期 Q-19：按业务系统维度的固定窗口限流（每分钟请求数）。
 *
 * <p>默认 600 次/分钟，可通过配置中心 key {@code auth.rateLimitPerMinute}（GLOBAL/SYSTEM 作用域）覆盖。</p>
 */
@Component
public class BpmRateLimiter {

    private final int defaultLimitPerMinute;
    private final Map<String, Window> windows = new ConcurrentHashMap<String, Window>();

    @Autowired(required = false)
    private BpmConfigCenterService configCenter;

    public BpmRateLimiter(@Value("${bpm.auth.rate-limit-per-minute:600}") int defaultLimitPerMinute) {
        this.defaultLimitPerMinute = defaultLimitPerMinute <= 0 ? 600 : defaultLimitPerMinute;
    }

    public boolean allow(String systemCode, String tokenId) {
        int limit = resolvedLimit(systemCode);
        if (limit <= 0) {
            return true;
        }
        String key = (systemCode == null ? "-" : systemCode) + "|" + (tokenId == null ? "-" : tokenId);
        long minute = System.currentTimeMillis() / 60000L;
        Window window = windows.computeIfAbsent(key, k -> new Window());
        synchronized (window) {
            if (window.minute != minute) {
                window.minute = minute;
                window.count = 0;
            }
            if (window.count >= limit) {
                return false;
            }
            window.count++;
            return true;
        }
    }

    private int resolvedLimit(String systemCode) {
        if (configCenter != null) {
            try {
                String raw = configCenter.getValue("auth.rateLimitPerMinute", systemCode, null, null, null);
                if (raw != null && !raw.trim().isEmpty()) {
                    int parsed = Integer.parseInt(raw.trim());
                    return Math.max(0, parsed);
                }
            } catch (Exception ignored) {
                // fall through to default
            }
        }
        return defaultLimitPerMinute;
    }

    private static class Window {
        long minute = -1;
        int count;
    }
}