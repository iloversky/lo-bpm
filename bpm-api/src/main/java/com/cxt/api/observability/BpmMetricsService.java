package com.cxt.api.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * B-09 指标服务：HTTP 请求计数/耗时同时写入 Micrometer（Prometheus 可采集）
 * 与内存快照（无注册中心或运维诊断接口直接查看）。
 */
@Service
public class BpmMetricsService {
    private final MeterRegistry registry;
    private final Map<String, LongAdder> counters = new ConcurrentHashMap<String, LongAdder>();
    private final Map<String, LongAdder> durations = new ConcurrentHashMap<String, LongAdder>();

    public BpmMetricsService(@Autowired(required = false) MeterRegistry registry) {
        this.registry = registry != null ? registry : new SimpleMeterRegistry();
    }

    public void recordHttp(String method, int status, long durationMs) {
        String m = method == null ? "UNKNOWN" : method.toUpperCase();
        String s = String.valueOf(status);
        bump("bpm_http_requests_total|method=" + m + "|status=" + s);
        durations.computeIfAbsent(m + "|" + s, k -> new LongAdder()).add(Math.max(0L, durationMs));
        try {
            Counter.builder("bpm_http_requests_total").description("BPM HTTP requests")
                    .tag("method", m).tag("status", s).register(registry).increment();
        } catch (Exception ignore) {
            // 指标异常不能影响主流程
        }
    }

    public void recordBusiness(String action, String result) {
        bump("bpm_business_operations_total|action=" + safe(action) + "|result=" + safe(result));
        try {
            Counter.builder("bpm_business_operations_total").description("BPM business operations")
                    .tag("action", safe(action)).tag("result", safe(result)).register(registry).increment();
        } catch (Exception ignore) {
        }
    }

    private void bump(String key) {
        counters.computeIfAbsent(key, k -> new LongAdder()).increment();
    }

    private static String safe(String s) {
        return s == null || s.trim().isEmpty() ? "unknown" : s.trim();
    }

    public Map<String, Object> snapshot() {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        Map<String, Long> req = new LinkedHashMap<String, Long>();
        for (Map.Entry<String, LongAdder> e : counters.entrySet()) {
            req.put(e.getKey().replace("|", ","), e.getValue().sum());
        }
        Map<String, Long> avgMs = new LinkedHashMap<String, Long>();
        for (Map.Entry<String, LongAdder> e : durations.entrySet()) {
            long total = e.getValue().sum();
            long count = 0;
            String prefix = "bpm_http_requests_total|method=" + e.getKey().split("\\|")[0] + "|status=" + e.getKey().split("\\|")[1];
            LongAdder c = counters.get(prefix);
            if (c != null) {
                count = c.sum();
            }
            avgMs.put(e.getKey(), count > 0 ? total / count : 0L);
        }
        out.put("counters", req);
        out.put("avgDurationMs", avgMs);
        out.put("meterRegistry", registry.getClass().getSimpleName());
        return out;
    }
}