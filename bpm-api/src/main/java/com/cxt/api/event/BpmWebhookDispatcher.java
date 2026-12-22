package com.cxt.api.event;

import com.cxt.api.mapper.BpmEventMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * B-05 Webhook 分发器：Outbox 事件扇出到订阅 -> 投递（签名/超时/重试指数退避/死信 DEAD）。
 */
@Service
public class BpmWebhookDispatcher {
    private static final Logger log = LoggerFactory.getLogger(BpmWebhookDispatcher.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final long DELIVERY_LOCK_MS = 120000L;

    public final BpmEventMapper mapper;
    public final BpmExternalCallLogger callLogger;

    public BpmWebhookDispatcher(BpmEventMapper mapper, BpmExternalCallLogger callLogger) {
        this.mapper = mapper;
        this.callLogger = callLogger;
    }

    public Map<String, Object> dispatch(Date now, int limit) {
        int safeLimit = limit <= 0 ? 50 : Math.min(limit, 200);
        Map<String, Object> summary = new LinkedHashMap<String, Object>();
        int events = 0;
        int deliveries = 0;
        List<Map<String, Object>> dueEvents = mapper.selectDueOutbox(now, safeLimit);
        for (Map<String, Object> event : dueEvents) {
            String id = BpmEventMaps.str(event, "id");
            String owner = UUID.randomUUID().toString();
            if (mapper.claimOutbox(id, owner, new Date(now.getTime() + 60000L), now) == 0) {
                continue;
            }
            events++;
            try {
                deliveries += fanOut(event, now);
                mapper.updateOutbox(id, "SUCCESS", BpmEventMaps.intVal(event, "retry_count", 0),
                        null, null, now);
            } catch (Exception e) {
                int retry = BpmEventMaps.intVal(event, "retry_count", 0) + 1;
                int max = BpmEventMaps.intVal(event, "max_retry", 5);
                String status = retry >= max ? "DEAD" : "PENDING";
                Date next = "DEAD".equals(status) ? null : new Date(now.getTime() + backoffMinutes(retry) * 60000L);
                mapper.updateOutbox(id, status, retry, next,
                        BpmExternalCallLogger.truncate(e.getMessage(), 1000), now);
                log.warn("[B-05] Outbox 事件扇出失败 id={} status={} err={}", id, status, e.getMessage());
            }
        }
        List<Map<String, Object>> dueDeliveries = mapper.selectDueDeliveries(now,
                new Date(now.getTime() - DELIVERY_LOCK_MS), safeLimit);
        for (Map<String, Object> delivery : dueDeliveries) {
            String id = BpmEventMaps.str(delivery, "id");
            if (mapper.claimDelivery(id, now, new Date(now.getTime() - DELIVERY_LOCK_MS)) == 0) {
                continue;
            }
            Map<String, Object> fresh = mapper.selectDeliveryById(id);
            if (fresh == null) {
                continue;
            }
            deliveries++;
            Map<String, Object> sub = mapper.selectSubscriptionById(BpmEventMaps.str(fresh, "subscription_id"));
            if (sub == null || BpmEventMaps.intVal(sub, "enabled", 0) != 1) {
                attemptAndSave(fresh, null, now);
            } else {
                attemptAndSave(fresh, sub, now);
            }
        }
        summary.put("events", events);
        summary.put("deliveries", deliveries);
        return summary;
    }

    private int fanOut(Map<String, Object> event, Date now) {
        String systemCode = BpmEventMaps.str(event, "system_code");
        String eventType = BpmEventMaps.str(event, "event_type");
        List<Map<String, Object>> subs = mapper.selectEnabledSubscriptions(systemCode);
        // Q-23：业务系统未配置专属统一待办订阅时回退 GLOBAL 订阅
        if (!"GLOBAL".equalsIgnoreCase(systemCode)) {
            List<Map<String, Object>> globalSubs = mapper.selectEnabledSubscriptions("GLOBAL");
            if (globalSubs != null && !globalSubs.isEmpty()) {
                List<Map<String, Object>> merged = new ArrayList<Map<String, Object>>();
                if (subs != null) {
                    merged.addAll(subs);
                }
                for (Map<String, Object> g : globalSubs) {
                    String gname = BpmEventMaps.str(g, "name", "");
                    if (gname.startsWith(BpmTodoIntegrationService.SUB_NAME_PREFIX)) {
                        merged.add(g);
                    }
                }
                subs = merged;
            }
        }
        int matched = 0;
        int attempted = 0;
        for (Map<String, Object> sub : subs) {
            if (!subscribed(sub, eventType)) {
                continue;
            }
            matched++;
            Map<String, Object> d = new LinkedHashMap<String, Object>();
            String deliveryId = UUID.randomUUID().toString();
            d.put("id", deliveryId);
            d.put("event_id", BpmEventMaps.str(event, "id"));
            d.put("subscription_id", BpmEventMaps.str(sub, "id"));
            d.put("system_code", systemCode);
            d.put("url", BpmEventMaps.str(sub, "url"));
            d.put("event_type", eventType);
            d.put("payload_json", BpmEventMaps.str(event, "payload_json"));
            d.put("status", "PENDING");
            d.put("attempt_count", 0);
            d.put("max_retry", BpmEventMaps.intVal(sub, "max_retry", 5));
            d.put("next_retry_at", null);
            d.put("last_status_code", null);
            d.put("last_error", null);
            d.put("last_attempt_at", null);
            d.put("created_at", now);
            d.put("updated_at", now);
            try {
                mapper.insertDelivery(d);
            } catch (org.springframework.dao.DuplicateKeyException dup) {
                continue;
            }
            if (mapper.claimDelivery(deliveryId, now, new Date(now.getTime() - DELIVERY_LOCK_MS)) > 0) {
                attemptAndSave(d, sub, now);
                attempted++;
            }
        }
        if (matched == 0) {
            log.debug("[B-05] 事件 {} 无匹配订阅，直接标记成功", event.get("id"));
        }
        return attempted;
    }

    private boolean subscribed(Map<String, Object> sub, String eventType) {
        String events = BpmEventMaps.str(sub, "events", "*");
        for (String part : events.split(",")) {
            String p = part.trim();
            if ("*".equals(p) || p.equals(eventType)) {
                return true;
            }
        }
        return false;
    }

    private void attemptAndSave(Map<String, Object> delivery, Map<String, Object> sub, Date now) {
        int attempt = BpmEventMaps.intVal(delivery, "attempt_count", 0) + 1;
        int maxRetry = BpmEventMaps.intVal(delivery, "max_retry", 5);
        String url = BpmEventMaps.str(delivery, "url");
        String body = BpmEventMaps.str(delivery, "payload_json");
        String status = "DEAD";
        String statusCode = null;
        String error = "未知错误";
        boolean success = false;
        long start = System.currentTimeMillis();
        if (sub == null) {
            error = "订阅不存在或已停用";
        } else {
            HttpURLConnection conn = null;
            try {
                String secret = BpmEventMaps.str(sub, "secret", "");
                String timestamp = String.valueOf(now.getTime() / 1000L);
                String nonce = UUID.randomUUID().toString().replace("-", "");
                String signature = BpmWebhookSigner.sign(secret, timestamp, nonce, body == null ? "" : body);
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setRequestMethod("POST");
                int timeout = Math.max(200, BpmEventMaps.intVal(sub, "timeout_ms", 3000));
                conn.setConnectTimeout(timeout);
                conn.setReadTimeout(timeout);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                conn.setRequestProperty(BpmWebhookSigner.HEADER_EVENT_ID, BpmEventMaps.str(delivery, "event_id", ""));
                conn.setRequestProperty(BpmWebhookSigner.HEADER_EVENT_TYPE,
                        BpmEventMaps.str(delivery, "event_type", ""));
                conn.setRequestProperty(BpmWebhookSigner.HEADER_TIMESTAMP, timestamp);
                conn.setRequestProperty(BpmWebhookSigner.HEADER_NONCE, nonce);
                conn.setRequestProperty(BpmWebhookSigner.HEADER_SIGNATURE, signature);
                // Q-23：统一待办订阅按配置的 Bearer Token 认证
                String subName = BpmEventMaps.str(sub, "name", "");
                if (subName.startsWith(BpmTodoIntegrationService.SUB_NAME_PREFIX)
                        && secret != null && !secret.isEmpty() && !"NONE".equalsIgnoreCase(secret)) {
                    conn.setRequestProperty("Authorization", "Bearer " + secret);
                }
                OutputStream os = conn.getOutputStream();
                os.write((body == null ? "" : body).getBytes(StandardCharsets.UTF_8));
                os.flush();
                os.close();
                int code = conn.getResponseCode();
                statusCode = String.valueOf(code);
                success = code >= 200 && code < 300;
                error = success ? null : "HTTP " + code;
                if (success) {
                    drain(conn.getInputStream());
                } else {
                    drain(conn.getErrorStream());
                }
            } catch (Exception e) {
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
                callLogger.record(BpmEventMaps.str(delivery, "system_code"), "WEBHOOK",
                        BpmEventMaps.str(sub, "name", "webhook"), "POST", url, success, statusCode,
                        System.currentTimeMillis() - start, error);
            }
        }
        Date nextRetryAt = null;
        if (success) {
            status = "SUCCESS";
        } else if (attempt >= maxRetry) {
            status = "DEAD";
        } else {
            status = "PENDING";
            nextRetryAt = new Date(now.getTime() + backoffMinutes(attempt) * 60000L);
        }
        mapper.updateDelivery(BpmEventMaps.str(delivery, "id"), status, attempt, nextRetryAt, statusCode,
                BpmExternalCallLogger.truncate(error, 1000), now);
    }

    private static void drain(InputStream in) {
        if (in == null) {
            return;
        }
        try {
            byte[] buf = new byte[512];
            while (in.read(buf) > 0) {
                // 丢弃响应体
            }
            in.close();
        } catch (Exception ignore) {
            // ignore
        }
    }

    public static long backoffMinutes(int attempt) {
        int shift = Math.min(Math.max(attempt - 1, 0), 6);
        return Math.min(60L, 1L << shift);
    }
}


