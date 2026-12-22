package com.cxt.api.event;

import com.cxt.api.config.BpmConfigCenterService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 四期 Q-23：统一待办对接配置（待办推送接口 / 任务完成通知接口）与事件监控。
 *
 * <p>通过 Outbox 订阅方式对接：保存配置时为业务系统维护两条专用订阅（TASK_CREATED → 推送接口，
 * TASK_COMPLETED → 完成通知接口），事件由 Flowable 监听器写入 Outbox，再经分发器幂等投递，
 * 失败按退避重试，超过 maxRetry 进入 DEAD 死信，可在管理端补推。</p>
 */
@Service
public class BpmTodoIntegrationService {

    public static final String KEY_ENABLED = "todo.unified.enabled";
    public static final String KEY_PUSH_URL = "todo.unified.pushUrl";
    public static final String KEY_COMPLETE_URL = "todo.unified.completeUrl";
    public static final String KEY_AUTH_TYPE = "todo.unified.authType";
    public static final String KEY_AUTH_TOKEN = "todo.unified.authToken";
    public static final String KEY_TIMEOUT_MS = "todo.unified.timeoutMs";
    public static final String KEY_MAX_RETRY = "todo.unified.maxRetry";

    public static final String SUB_NAME_PREFIX = "[统一待办]";

    private final BpmConfigCenterService configCenter;
    private final BpmOutboxService outboxService;
    private final JdbcTemplate jdbcTemplate;
    private final boolean dispatchEnabled;

    public BpmTodoIntegrationService(BpmConfigCenterService configCenter,
                                     BpmOutboxService outboxService,
                                     JdbcTemplate jdbcTemplate,
                                     @Value("${bpm.todo.dispatch.enabled:true}") boolean dispatchEnabled) {
        this.configCenter = configCenter;
        this.outboxService = outboxService;
        this.jdbcTemplate = jdbcTemplate;
        this.dispatchEnabled = dispatchEnabled;
    }

    public boolean isDispatchEnabled() {
        return dispatchEnabled;
    }

    public Map<String, Object> getConfig(String systemCode, String processKey) {
        Map<String, Object> cfg = new LinkedHashMap<String, Object>();
        cfg.put("systemCode", systemCode);
        cfg.put("processKey", processKey);
        cfg.put("enabled", Boolean.parseBoolean(configCenter.getValue(KEY_ENABLED, systemCode, processKey, null, "false")));
        cfg.put("pushUrl", configCenter.getValue(KEY_PUSH_URL, systemCode, processKey, null, ""));
        cfg.put("completeUrl", configCenter.getValue(KEY_COMPLETE_URL, systemCode, processKey, null, ""));
        cfg.put("authType", configCenter.getValue(KEY_AUTH_TYPE, systemCode, processKey, null, "NONE"));
        String token = configCenter.getValue(KEY_AUTH_TOKEN, systemCode, processKey, null, "");
        cfg.put("authTokenMasked", token == null || token.isEmpty() ? "" : "******");
        cfg.put("timeoutMs", parseInt(configCenter.getValue(KEY_TIMEOUT_MS, systemCode, processKey, null, "3000"), 3000));
        cfg.put("maxRetry", parseInt(configCenter.getValue(KEY_MAX_RETRY, systemCode, processKey, null, "5"), 5));
        return cfg;
    }

    public Map<String, Object> saveConfig(Map<String, Object> body, String operator) {
        if (body == null) {
            throw new IllegalArgumentException("统一待办配置请求不能为空");
        }
        String scopeType = trimToNull(str(body.get("scopeType")));
        String scopeKey = trimToNull(str(body.get("scopeKey")));
        String systemCode = trimToNull(str(body.get("systemCode")));
        String processKey = trimToNull(str(body.get("processKey")));
        if (scopeType == null) {
            if (processKey != null) {
                scopeType = "PROCESS";
                scopeKey = processKey;
            } else if (systemCode != null) {
                scopeType = "SYSTEM";
                scopeKey = systemCode;
            } else {
                scopeType = "GLOBAL";
                scopeKey = "GLOBAL";
            }
        }
        if (scopeKey == null && !"GLOBAL".equalsIgnoreCase(scopeType)) {
            scopeKey = "PROCESS".equalsIgnoreCase(scopeType) ? processKey : systemCode;
        }
        String pushUrl = trimToNull(str(body.get("pushUrl")));
        String completeUrl = trimToNull(str(body.get("completeUrl")));
        validateUrl(pushUrl, "pushUrl");
        validateUrl(completeUrl, "completeUrl");
        String authType = trimToNull(str(body.get("authType")));
        authType = authType == null ? "NONE" : authType.toUpperCase();
        if (!"NONE".equals(authType) && !"BEARER".equals(authType)) {
            throw new IllegalArgumentException("authType 仅支持 NONE / BEARER");
        }
        boolean enabled = isTrue(body.get("enabled"));
        int timeoutMs = clamp(parseInt(str(body.get("timeoutMs")), 3000), 200, 60000);
        int maxRetry = clamp(parseInt(str(body.get("maxRetry")), 5), 1, 20);
        List<String> saved = new ArrayList<String>();
        put(scopeType, scopeKey, KEY_ENABLED, String.valueOf(enabled), "BOOLEAN", false, operator, saved);
        if (body.containsKey("pushUrl")) {
            put(scopeType, scopeKey, KEY_PUSH_URL, pushUrl == null ? "" : pushUrl, "STRING", false, operator, saved);
        }
        if (body.containsKey("completeUrl")) {
            put(scopeType, scopeKey, KEY_COMPLETE_URL, completeUrl == null ? "" : completeUrl, "STRING", false, operator, saved);
        }
        if (body.containsKey("authType")) {
            put(scopeType, scopeKey, KEY_AUTH_TYPE, authType, "STRING", false, operator, saved);
        }
        if (body.containsKey("authToken")) {
            String token = str(body.get("authToken"));
            if (token != null && !"******".equals(token.trim())) {
                put(scopeType, scopeKey, KEY_AUTH_TOKEN, token.trim(), "SECRET", true, operator, saved);
            }
        }
        put(scopeType, scopeKey, KEY_TIMEOUT_MS, String.valueOf(timeoutMs), "NUMBER", false, operator, saved);
        put(scopeType, scopeKey, KEY_MAX_RETRY, String.valueOf(maxRetry), "NUMBER", false, operator, saved);

        String targetSystem = "GLOBAL".equalsIgnoreCase(scopeType) ? "GLOBAL" : ("PROCESS".equalsIgnoreCase(scopeType) ? "GLOBAL" : scopeKey);
        String token = configCenter.getValue(KEY_AUTH_TOKEN, systemCode, processKey, null, "");
        String subSecret = token == null || token.isEmpty() ? "NONE" : token;
        if ("GLOBAL".equalsIgnoreCase(targetSystem) || "GLOBAL".equalsIgnoreCase(scopeType)) {
            // 全局配置：为 TASK_* 事件准备 GLOBAL 订阅（分发器对未命中系统订阅时回退 GLOBAL）
            upsertSubscription("todo-push-GLOBAL", "GLOBAL", "[统一待办] 待办推送-GLOBAL", pushUrl, "TASK_CREATED",
                    subSecret, enabled && pushUrl != null, timeoutMs, maxRetry);
            upsertSubscription("todo-complete-GLOBAL", "GLOBAL", "[统一待办] 完成通知-GLOBAL", completeUrl, "TASK_COMPLETED",
                    subSecret, enabled && completeUrl != null, timeoutMs, maxRetry);
        } else {
            upsertSubscription("todo-push-" + targetSystem, targetSystem, "[统一待办] 待办推送-" + targetSystem, pushUrl, "TASK_CREATED",
                    subSecret, enabled && pushUrl != null, timeoutMs, maxRetry);
            upsertSubscription("todo-complete-" + targetSystem, targetSystem, "[统一待办] 完成通知-" + targetSystem, completeUrl, "TASK_COMPLETED",
                    subSecret, enabled && completeUrl != null, timeoutMs, maxRetry);
        }
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("scopeType", scopeType);
        result.put("scopeKey", scopeKey);
        result.put("savedKeys", saved);
        result.put("effective", getConfig(systemCode, processKey));
        return result;
    }

    public Map<String, Object> publishTestEvent(Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("测试事件请求不能为空");
        }
        String systemCode = strOr(body.get("systemCode"), "GLOBAL");
        String taskId = strOr(body.get("taskId"), "T-TEST-" + System.currentTimeMillis());
        String eventType = strOr(body.get("eventType"), "TASK_CREATED").toUpperCase();
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("taskId", taskId);
        payload.put("taskName", strOr(body.get("taskName"), "测试待办任务"));
        payload.put("processInstanceId", strOr(body.get("processInstanceId"), "PI-TEST-001"));
        payload.put("processDefinitionKey", strOr(body.get("processDefinitionKey"), "test_process"));
        payload.put("taskDefinitionKey", strOr(body.get("taskDefinitionKey"), "userTask1"));
        payload.put("assignee", strOr(body.get("assignee"), "test-user"));
        payload.put("systemCode", systemCode);
        payload.put("timestamp", System.currentTimeMillis());
        Map<String, Object> event = outboxService.publish(systemCode, eventType, "TASK", taskId, payload,
                "todo:test:" + eventType + ":" + taskId, 5);
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("event", event);
        result.put("dispatch", outboxService.dispatch(System.currentTimeMillis(), 50));
        return result;
    }

    public Map<String, Object> dispatchNow() {
        return outboxService.dispatch(System.currentTimeMillis(), 100);
    }

    public List<Map<String, Object>> taskEvents(String systemCode, String status, int limit) {
        StringBuilder sql = new StringBuilder("SELECT * FROM bpm_outbox_event WHERE event_type IN ('TASK_CREATED','TASK_COMPLETED')");
        List<Object> args = new ArrayList<Object>();
        if (notBlank(systemCode)) {
            sql.append(" AND system_code = ?");
            args.add(systemCode.trim());
        }
        if (notBlank(status)) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY created_at DESC LIMIT ?");
        args.add(limit <= 0 ? 100 : Math.min(limit, 500));
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    public Map<String, Object> monitor(String systemCode) {
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        String sysFilter = notBlank(systemCode) ? " AND system_code = ?" : "";
        Object[] args = notBlank(systemCode) ? new Object[] {systemCode.trim()} : new Object[0];
        for (String status : new String[] {"PENDING", "SUCCESS", "DEAD", "FAILED"}) {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM bpm_outbox_event WHERE event_type IN ('TASK_CREATED','TASK_COMPLETED') AND status = ?" + sysFilter,
                    Integer.class, prepend(status, args));
            result.put("outbox_" + status, count == null ? 0 : count);
        }
        Integer totalDeliveries = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM bpm_webhook_delivery WHERE event_type IN ('TASK_CREATED','TASK_COMPLETED')" + sysFilter,
                Integer.class, args);
        Integer deadDeliveries = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM bpm_webhook_delivery WHERE event_type IN ('TASK_CREATED','TASK_COMPLETED') AND status = 'DEAD'" + sysFilter,
                Integer.class, args);
        result.put("deliveriesTotal", totalDeliveries == null ? 0 : totalDeliveries);
        result.put("deliveriesDead", deadDeliveries == null ? 0 : deadDeliveries);
        result.put("dispatchEnabled", dispatchEnabled);
        return result;
    }

    public boolean replayEvent(String eventId) {
        return outboxService.replayEvent(eventId);
    }

    /** 供监听器调用：发布任务事件到 Outbox（失败仅记录，不影响流程）。 */
    public void publishTaskEvent(String systemCode, String eventType, String taskId, Map<String, Object> payload,
                                 int maxRetry) {
        String sys = notBlank(systemCode) ? systemCode.trim() : "GLOBAL";
        String idem = "todo:" + eventType + ":" + taskId;
        outboxService.publish(sys, eventType, "TASK", taskId, payload, idem, maxRetry);
    }

    private void upsertSubscription(String id, String systemCode, String name, String url, String events, String secret,
                                    boolean enabled, int timeoutMs, int maxRetry) {
        Map<String, Object> sub = new LinkedHashMap<String, Object>();
        sub.put("id", id);
        sub.put("systemCode", systemCode);
        sub.put("name", name);
        sub.put("url", notBlank(url) ? url : "http://127.0.0.1:1/disabled-" + id);
        sub.put("secret", secret == null || secret.isEmpty() ? "NONE" : secret);
        sub.put("events", events);
        sub.put("enabled", enabled);
        sub.put("timeoutMs", timeoutMs);
        sub.put("maxRetry", maxRetry);
        outboxService.saveSubscription(sub);
    }

    private void put(String scopeType, String scopeKey, String key, String value, String valueType,
                     boolean secret, String operator, List<String> saved) {
        Map<String, Object> item = new LinkedHashMap<String, Object>();
        item.put("scopeType", scopeType);
        item.put("scopeKey", scopeKey);
        item.put("configKey", key);
        item.put("value", value == null ? "" : value);
        item.put("valueType", valueType);
        item.put("secret", secret);
        item.put("enabled", true);
        item.put("description", "Q-23 统一待办配置");
        configCenter.upsert(item, operator);
        saved.add(key);
    }

    private static void validateUrl(String url, String field) {
        if (url != null && !url.startsWith("http://") && !url.startsWith("https://")) {
            throw new IllegalArgumentException(field + " 必须以 http:// 或 https:// 开头");
        }
    }

    private static Object[] prepend(String first, Object[] rest) {
        Object[] all = new Object[rest.length + 1];
        all[0] = first;
        System.arraycopy(rest, 0, all, 1, rest.length);
        return all;
    }

    private static int parseInt(String raw, int defaultValue) {
        try {
            return Integer.parseInt(raw == null ? "" : raw.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static boolean isTrue(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value == null) {
            return false;
        }
        String s = String.valueOf(value).trim();
        return "true".equalsIgnoreCase(s) || "1".equals(s) || "yes".equalsIgnoreCase(s);
    }

    private static boolean notBlank(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private static String str(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static String strOr(Object value, String defaultValue) {
        String s = str(value);
        return s == null || s.trim().isEmpty() ? defaultValue : s.trim();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String t = value.trim();
        return t.isEmpty() ? null : t;
    }
}