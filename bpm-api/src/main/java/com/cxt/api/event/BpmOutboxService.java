package com.cxt.api.event;

import com.cxt.api.mapper.BpmEventMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * B-05 事务 Outbox 发布 / Webhook 订阅管理 / 死信重放入口。
 */
@Service
public class BpmOutboxService {
    private static final ObjectMapper JSON = new ObjectMapper();
    public final BpmEventMapper mapper;
    public final BpmWebhookDispatcher dispatcher;

    public BpmOutboxService(BpmEventMapper mapper, BpmWebhookDispatcher dispatcher) {
        this.mapper = mapper;
        this.dispatcher = dispatcher;
    }

    public Map<String, Object> publish(String systemCode, String eventType, String aggregateType, String aggregateId,
                                       Object payload, String idempotencyKey, Integer maxRetry) {
        if (systemCode == null || systemCode.trim().isEmpty()) {
            throw new IllegalArgumentException("systemCode 不能为空");
        }
        if (eventType == null || eventType.trim().isEmpty()) {
            throw new IllegalArgumentException("eventType 不能为空");
        }
        String idem = idempotencyKey == null || idempotencyKey.trim().isEmpty()
                ? UUID.randomUUID().toString() : idempotencyKey.trim();
        Map<String, Object> existing = mapper.selectOutboxByIdem(idem);
        if (existing != null) {
            return existing;
        }
        String payloadJson;
        try {
            payloadJson = payload instanceof String ? (String) payload : JSON.writeValueAsString(payload);
        } catch (Exception e) {
            throw new IllegalArgumentException("payload 序列化失败: " + e.getMessage());
        }
        Date now = new Date();
        Map<String, Object> e = new LinkedHashMap<String, Object>();
        e.put("id", UUID.randomUUID().toString());
        e.put("system_code", systemCode.trim());
        e.put("event_type", eventType.trim());
        e.put("aggregate_type", aggregateType);
        e.put("aggregate_id", aggregateId);
        e.put("payload_json", payloadJson == null ? "{}" : payloadJson);
        e.put("status", "PENDING");
        e.put("retry_count", 0);
        e.put("max_retry", maxRetry == null || maxRetry <= 0 ? 5 : maxRetry);
        e.put("next_retry_at", null);
        e.put("last_error", null);
        e.put("idempotency_key", idem);
        e.put("locked_by", null);
        e.put("locked_until", null);
        e.put("created_at", now);
        e.put("updated_at", now);
        try {
            mapper.insertOutbox(e);
        } catch (DuplicateKeyException dup) {
            return mapper.selectOutboxByIdem(idem);
        }
        return e;
    }

    public Map<String, Object> saveSubscription(Map<String, Object> req) {
        if (req == null) {
            throw new IllegalArgumentException("订阅请求不能为空");
        }
        String systemCode = BpmEventMaps.str(req, "systemCode");
        String name = BpmEventMaps.str(req, "name");
        String url = BpmEventMaps.str(req, "url");
        String secret = BpmEventMaps.str(req, "secret");
        if (systemCode == null || name == null || url == null || secret == null) {
            throw new IllegalArgumentException("systemCode、name、url、secret 不能为空");
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            throw new IllegalArgumentException("url 必须以 http:// 或 https:// 开头");
        }
        String id = BpmEventMaps.str(req, "id");
        Map<String, Object> existing = id == null ? null : mapper.selectSubscriptionById(id);
        Date now = new Date();
        Map<String, Object> s = new LinkedHashMap<String, Object>();
        s.put("id", existing != null ? id : UUID.randomUUID().toString());
        s.put("system_code", systemCode);
        s.put("name", name);
        s.put("url", url);
        s.put("secret", secret);
        s.put("events", BpmEventMaps.str(req, "events", "*"));
        s.put("enabled", !req.containsKey("enabled") || BpmEventMaps.isTrue(req.get("enabled")) ? 1 : 0);
        s.put("timeout_ms", BpmEventMaps.intVal(req, "timeoutMs", 3000));
        s.put("max_retry", BpmEventMaps.intVal(req, "maxRetry", 5));
        s.put("created_at", existing != null ? BpmEventMaps.date(existing, "created_at") : now);
        s.put("updated_at", now);
        if (existing != null) {
            mapper.updateSubscription(s);
        } else {
            mapper.insertSubscription(s);
        }
        return s;
    }

    public List<Map<String, Object>> listSubscriptions(String systemCode) {
        return mapper.selectSubscriptions(systemCode);
    }

    public List<Map<String, Object>> listOutbox(String systemCode, String status, int limit) {
        return mapper.selectOutboxList(systemCode, status, clamp(limit));
    }

    public List<Map<String, Object>> listDeliveries(String systemCode, String status, int limit) {
        return mapper.selectDeliveryList(systemCode, status, clamp(limit));
    }

    public boolean replayEvent(String eventId) {
        Map<String, Object> event = mapper.selectOutboxById(eventId);
        if (event == null) {
            return false;
        }
        Date now = new Date();
        mapper.replayOutbox(eventId, now);
        // 重置该事件下失败/死信投递
        List<Map<String, Object>> deliveries = mapper.selectDeliveryList(null, null, 1000);
        for (Map<String, Object> d : deliveries) {
            if (eventId.equals(BpmEventMaps.str(d, "event_id"))) {
                String status = BpmEventMaps.str(d, "status");
                if ("DEAD".equals(status) || "PENDING".equals(status)) {
                    mapper.replayDelivery(BpmEventMaps.str(d, "id"), now);
                }
            }
        }
        return true;
    }

    public boolean replayDelivery(String deliveryId) {
        if (mapper.selectDeliveryById(deliveryId) == null) {
            return false;
        }
        mapper.replayDelivery(deliveryId, new Date());
        return true;
    }

    public Map<String, Object> dispatch(Long nowMillis, Integer limit) {
        return dispatcher.dispatch(nowMillis == null ? new Date() : new Date(nowMillis),
                limit == null ? 50 : limit);
    }

    private static int clamp(int limit) {
        return limit <= 0 ? 100 : Math.min(limit, 500);
    }
}
