package com.cxt.api.observability;

import org.slf4j.MDC;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/** B-09 链路追踪上下文：traceId 进入 MDC / 响应头，日志统一携带。 */
public final class BpmTraceContext {
    public static final String HEADER = "X-Bpm-Trace-Id";
    public static final String MDC_TRACE_ID = "traceId";
    public static final String MDC_TENANT = "tenant";
    public static final String MDC_URI = "uri";
    private static final Pattern SAFE = Pattern.compile("^[A-Za-z0-9_-]{8,64}$");

    private BpmTraceContext() {
    }

    public static String resolveOrCreate(String incoming) {
        if (incoming != null && SAFE.matcher(incoming.trim()).matches()) {
            return incoming.trim();
        }
        return UUID.randomUUID().toString().replace("-", "");
    }

    public static String currentTraceId() {
        return MDC.get(MDC_TRACE_ID);
    }

    public static void bind(String traceId, String tenant, String uri) {
        MDC.put(MDC_TRACE_ID, traceId);
        if (tenant != null) {
            MDC.put(MDC_TENANT, tenant);
        } else {
            MDC.remove(MDC_TENANT);
        }
        if (uri != null) {
            MDC.put(MDC_URI, uri);
        }
    }

    public static void clear() {
        MDC.remove(MDC_TRACE_ID);
        MDC.remove(MDC_TENANT);
        MDC.remove(MDC_URI);
    }

    public static Map<String, String> snapshot() {
        Map<String, String> m = new LinkedHashMap<String, String>();
        m.put(MDC_TRACE_ID, MDC.get(MDC_TRACE_ID));
        m.put(MDC_TENANT, MDC.get(MDC_TENANT));
        m.put(MDC_URI, MDC.get(MDC_URI));
        return m;
    }
}