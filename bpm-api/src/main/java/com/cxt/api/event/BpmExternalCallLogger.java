package com.cxt.api.event;

import com.cxt.api.mapper.BpmEventMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * B-05 外部调用日志与基础指标：每次 Webhook / 钉钉等外部调用记录耗时、结果，并累计内存计数供 B-09 暴露。
 */
@Service
public class BpmExternalCallLogger {
    private static final Logger log = LoggerFactory.getLogger(BpmExternalCallLogger.class);

    public final BpmEventMapper mapper;
    private final Map<String, LongAdder> counters = new ConcurrentHashMap<String, LongAdder>();

    public BpmExternalCallLogger(BpmEventMapper mapper) {
        this.mapper = mapper;
    }

    public void record(String systemCode, String callType, String target, String method, String url,
                       boolean success, String statusCode, long durationMs, String errorMessage) {
        try {
            Map<String, Object> c = new LinkedHashMap<String, Object>();
            c.put("id", UUID.randomUUID().toString());
            c.put("system_code", systemCode);
            c.put("call_type", callType);
            c.put("target", target);
            c.put("method", method);
            c.put("url", url);
            c.put("success", success ? 1 : 0);
            c.put("status_code", statusCode);
            c.put("duration_ms", durationMs);
            c.put("error_message", truncate(errorMessage, 1000));
            c.put("created_at", new Date());
            mapper.insertExternalCall(c);
        } catch (Exception e) {
            log.warn("[B-05] 写外部调用日志失败 type={} url={}: {}", callType, url, e.getMessage());
        }
        String key = (systemCode == null ? "-" : systemCode) + "." + callType + "." + (success ? "success" : "failure");
        LongAdder adder = counters.get(key);
        if (adder == null) {
            counters.putIfAbsent(key, new LongAdder());
            adder = counters.get(key);
        }
        adder.increment();
    }

    public Map<String, Long> snapshotMetrics() {
        Map<String, Long> out = new LinkedHashMap<String, Long>();
        for (Map.Entry<String, LongAdder> e : counters.entrySet()) {
            out.put(e.getKey(), e.getValue().sum());
        }
        return out;
    }

    public void resetMetrics() {
        counters.clear();
    }

    public List<Map<String, Object>> list(String systemCode, String callType, int limit) {
        return mapper.selectExternalCalls(systemCode, callType, clamp(limit));
    }

    private static int clamp(int limit) {
        return limit <= 0 ? 100 : Math.min(limit, 500);
    }

    public static String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}