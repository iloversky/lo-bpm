package com.cxt.api.support;

import com.cxt.api.mapper.BpmEventMapper;
import org.springframework.dao.DuplicateKeyException;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * B-05 内存 Mapper：模拟 Outbox / 订阅 / 投递 / 模板 / 日志表。
 */
public class InMemoryBpmEventMapper implements BpmEventMapper {
    public final Map<String, Map<String, Object>> outbox = new LinkedHashMap<String, Map<String, Object>>();
    public final Map<String, Map<String, Object>> subscriptions = new LinkedHashMap<String, Map<String, Object>>();
    public final Map<String, Map<String, Object>> deliveries = new LinkedHashMap<String, Map<String, Object>>();
    public final Map<String, Map<String, Object>> templates = new LinkedHashMap<String, Map<String, Object>>();
    public final List<Map<String, Object>> notifyLogs = new ArrayList<Map<String, Object>>();
    public final List<Map<String, Object>> callLogs = new ArrayList<Map<String, Object>>();

    private static Map<String, Object> copy(Map<String, Object> m) {
        return m == null ? null : new LinkedHashMap<String, Object>(m);
    }

    private static boolean due(Object next, Date now) {
        return next == null || !((Date) next).after(now);
    }

    private static boolean before(Object d, Date limit) {
        return d instanceof Date && ((Date) d).before(limit);
    }

    public synchronized int insertOutbox(Map<String, Object> e) {
        for (Map<String, Object> x : outbox.values()) {
            if (String.valueOf(x.get("idempotency_key")).equals(String.valueOf(e.get("idempotency_key")))) {
                throw new DuplicateKeyException("uk_bpm_outbox_idem");
            }
        }
        outbox.put((String) e.get("id"), copy(e));
        return 1;
    }

    public synchronized Map<String, Object> selectOutboxById(String id) {
        return copy(outbox.get(id));
    }

    public synchronized Map<String, Object> selectOutboxByIdem(String key) {
        for (Map<String, Object> x : outbox.values()) {
            if (key.equals(x.get("idempotency_key"))) {
                return copy(x);
            }
        }
        return null;
    }

    public synchronized List<Map<String, Object>> selectDueOutbox(Date now, int limit) {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> x : outbox.values()) {
            if ("PENDING".equals(x.get("status")) && due(x.get("next_retry_at"), now) && out.size() < limit) {
                out.add(copy(x));
            }
        }
        return out;
    }

    public synchronized int claimOutbox(String id, String owner, Date lockUntil, Date now) {
        Map<String, Object> x = outbox.get(id);
        if (x == null) {
            return 0;
        }
        boolean ok = ("PENDING".equals(x.get("status")) && due(x.get("next_retry_at"), now))
                || ("PROCESSING".equals(x.get("status")) && before(x.get("locked_until"), now));
        if (!ok) {
            return 0;
        }
        x.put("status", "PROCESSING");
        x.put("locked_by", owner);
        x.put("locked_until", lockUntil);
        x.put("updated_at", now);
        return 1;
    }

    public synchronized int updateOutbox(String id, String status, int retryCount, Date nextRetryAt,
                                         String lastError, Date now) {
        Map<String, Object> x = outbox.get(id);
        if (x == null) {
            return 0;
        }
        x.put("status", status);
        x.put("retry_count", retryCount);
        x.put("next_retry_at", nextRetryAt);
        x.put("last_error", lastError);
        x.put("locked_by", null);
        x.put("locked_until", null);
        x.put("updated_at", now);
        return 1;
    }

    public synchronized int replayOutbox(String id, Date now) {
        Map<String, Object> x = outbox.get(id);
        if (x == null) {
            return 0;
        }
        x.put("status", "PENDING");
        x.put("next_retry_at", null);
        x.put("last_error", null);
        x.put("locked_by", null);
        x.put("locked_until", null);
        x.put("updated_at", now);
        return 1;
    }

    public synchronized List<Map<String, Object>> selectOutboxList(String systemCode, String status, int limit) {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> x : outbox.values()) {
            if (systemCode != null && !systemCode.equals(x.get("system_code"))) {
                continue;
            }
            if (status != null && !status.equals(x.get("status"))) {
                continue;
            }
            if (out.size() < limit) {
                out.add(copy(x));
            }
        }
        return out;
    }

    public synchronized int insertSubscription(Map<String, Object> s) {
        subscriptions.put((String) s.get("id"), copy(s));
        return 1;
    }

    public synchronized int updateSubscription(Map<String, Object> s) {
        subscriptions.put((String) s.get("id"), copy(s));
        return 1;
    }

    public synchronized Map<String, Object> selectSubscriptionById(String id) {
        return copy(subscriptions.get(id));
    }

    public synchronized List<Map<String, Object>> selectSubscriptions(String systemCode) {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> s : subscriptions.values()) {
            if (systemCode == null || systemCode.equals(s.get("system_code"))) {
                out.add(copy(s));
            }
        }
        return out;
    }

    public synchronized List<Map<String, Object>> selectEnabledSubscriptions(String systemCode) {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> s : subscriptions.values()) {
            if (systemCode.equals(s.get("system_code")) && String.valueOf(s.get("enabled")).equals("1")) {
                out.add(copy(s));
            }
        }
        return out;
    }

    public synchronized int insertDelivery(Map<String, Object> d) {
        for (Map<String, Object> x : deliveries.values()) {
            if (String.valueOf(x.get("event_id")).equals(String.valueOf(d.get("event_id")))
                    && String.valueOf(x.get("subscription_id")).equals(String.valueOf(d.get("subscription_id")))) {
                throw new DuplicateKeyException("uk_bpm_delivery_event_sub");
            }
        }
        deliveries.put((String) d.get("id"), copy(d));
        return 1;
    }

    public synchronized Map<String, Object> selectDeliveryById(String id) {
        return copy(deliveries.get(id));
    }

    public synchronized List<Map<String, Object>> selectDueDeliveries(Date now, Date lockBefore, int limit) {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> x : deliveries.values()) {
            boolean ok = ("PENDING".equals(x.get("status")) && due(x.get("next_retry_at"), now))
                    || ("SENDING".equals(x.get("status")) && before(x.get("updated_at"), lockBefore));
            if (ok && out.size() < limit) {
                out.add(copy(x));
            }
        }
        return out;
    }

    public synchronized int claimDelivery(String id, Date now, Date lockBefore) {
        Map<String, Object> x = deliveries.get(id);
        if (x == null) {
            return 0;
        }
        boolean ok = ("PENDING".equals(x.get("status")) && due(x.get("next_retry_at"), now))
                || ("SENDING".equals(x.get("status")) && before(x.get("updated_at"), lockBefore));
        if (!ok) {
            return 0;
        }
        x.put("status", "SENDING");
        x.put("updated_at", now);
        return 1;
    }

    public synchronized int updateDelivery(String id, String status, int attemptCount, Date nextRetryAt,
                                           String statusCode, String lastError, Date now) {
        Map<String, Object> x = deliveries.get(id);
        if (x == null) {
            return 0;
        }
        x.put("status", status);
        x.put("attempt_count", attemptCount);
        x.put("next_retry_at", nextRetryAt);
        x.put("last_status_code", statusCode);
        x.put("last_error", lastError);
        x.put("last_attempt_at", now);
        x.put("updated_at", now);
        return 1;
    }

    public synchronized int replayDelivery(String id, Date now) {
        Map<String, Object> x = deliveries.get(id);
        if (x == null) {
            return 0;
        }
        x.put("status", "PENDING");
        x.put("attempt_count", 0);
        x.put("next_retry_at", null);
        x.put("last_error", null);
        x.put("updated_at", now);
        return 1;
    }

    public synchronized List<Map<String, Object>> selectDeliveryList(String systemCode, String status, int limit) {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> x : deliveries.values()) {
            if (systemCode != null && !systemCode.equals(x.get("system_code"))) {
                continue;
            }
            if (status != null && !status.equals(x.get("status"))) {
                continue;
            }
            if (out.size() < limit) {
                out.add(copy(x));
            }
        }
        return out;
    }

    private static String tplKey(String systemCode, String code, String channel) {
        return systemCode + "|" + code + "|" + channel;
    }

    public synchronized Map<String, Object> selectTemplate(String systemCode, String code, String channel) {
        return copy(templates.get(tplKey(systemCode, code, channel)));
    }

    public synchronized int insertTemplate(Map<String, Object> t) {
        templates.put(tplKey(String.valueOf(t.get("system_code")), String.valueOf(t.get("template_code")),
                String.valueOf(t.get("channel"))), copy(t));
        return 1;
    }

    public synchronized int updateTemplate(Map<String, Object> t) {
        templates.put(tplKey(String.valueOf(t.get("system_code")), String.valueOf(t.get("template_code")),
                String.valueOf(t.get("channel"))), copy(t));
        return 1;
    }

    public synchronized List<Map<String, Object>> selectTemplates(String systemCode) {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> t : templates.values()) {
            if (systemCode == null || systemCode.equals(t.get("system_code"))) {
                out.add(copy(t));
            }
        }
        return out;
    }

    public synchronized int insertNotifyLog(Map<String, Object> l) {
        notifyLogs.add(copy(l));
        return 1;
    }

    public synchronized List<Map<String, Object>> selectNotifyLogs(String systemCode, int limit) {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        for (int i = notifyLogs.size() - 1; i >= 0 && out.size() < limit; i--) {
            Map<String, Object> l = notifyLogs.get(i);
            if (systemCode == null || systemCode.equals(l.get("system_code"))) {
                out.add(copy(l));
            }
        }
        return out;
    }

    public synchronized int insertExternalCall(Map<String, Object> c) {
        callLogs.add(copy(c));
        return 1;
    }

    public synchronized List<Map<String, Object>> selectExternalCalls(String systemCode, String callType, int limit) {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        for (int i = callLogs.size() - 1; i >= 0 && out.size() < limit; i--) {
            Map<String, Object> c = callLogs.get(i);
            if (systemCode != null && !systemCode.equals(c.get("system_code"))) {
                continue;
            }
            if (callType != null && !callType.equals(c.get("call_type"))) {
                continue;
            }
            out.add(copy(c));
        }
        return out;
    }
}