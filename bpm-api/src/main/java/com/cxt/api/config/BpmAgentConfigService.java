package com.cxt.api.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 四期 Q-25：代理配置（待办任务委托处理信息外部查询接口）。
 *
 * <p>仅保存接口配置与查询缓存，不保存人员主数据；支持认证、超时、缓存、降级（保持原办理人）与外部调用审计，
 * 按 GLOBAL / SYSTEM（systemCode）/ PROCESS（processKey）生效。</p>
 */
@Service
public class BpmAgentConfigService {

    public static final String KEY_ENABLED = "agent.external.enabled";
    public static final String KEY_ENDPOINT = "agent.external.endpoint";
    public static final String KEY_AUTH_TYPE = "agent.external.authType";
    public static final String KEY_AUTH_TOKEN = "agent.external.authToken";
    public static final String KEY_TIMEOUT_MS = "agent.external.timeoutMs";
    public static final String KEY_CACHE_TTL = "agent.external.cacheTtlSeconds";
    public static final String KEY_FALLBACK = "agent.external.fallback";

    private final BpmConfigCenterService configCenter;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Map<String, CachedAgents> cache = new ConcurrentHashMap<String, CachedAgents>();

    public BpmAgentConfigService(BpmConfigCenterService configCenter, JdbcTemplate jdbcTemplate) {
        this.configCenter = configCenter;
        this.jdbcTemplate = jdbcTemplate;
    }

    public Map<String, Object> getConfig(String systemCode, String processKey) {
        Map<String, Object> cfg = new LinkedHashMap<String, Object>();
        cfg.put("systemCode", systemCode);
        cfg.put("processKey", processKey);
        cfg.put("enabled", Boolean.parseBoolean(configCenter.getValue(KEY_ENABLED, systemCode, processKey, null, "false")));
        cfg.put("endpoint", configCenter.getValue(KEY_ENDPOINT, systemCode, processKey, null, ""));
        cfg.put("authType", configCenter.getValue(KEY_AUTH_TYPE, systemCode, processKey, null, "NONE"));
        String token = configCenter.getValue(KEY_AUTH_TOKEN, systemCode, processKey, null, "");
        cfg.put("authTokenMasked", token == null || token.isEmpty() ? "" : "******");
        cfg.put("timeoutMs", parseInt(configCenter.getValue(KEY_TIMEOUT_MS, systemCode, processKey, null, "3000"), 3000));
        cfg.put("cacheTtlSeconds", parseInt(configCenter.getValue(KEY_CACHE_TTL, systemCode, processKey, null, "60"), 60));
        cfg.put("fallback", configCenter.getValue(KEY_FALLBACK, systemCode, processKey, null, "KEEP_ASSIGNEE"));
        return cfg;
    }

    public Map<String, Object> saveConfig(Map<String, Object> body, String operator) {
        if (body == null) {
            throw new IllegalArgumentException("代理配置请求不能为空");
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
        String authType = str(body.get("authType")) == null ? "NONE" : str(body.get("authType")).toUpperCase();
        if (!java.util.Arrays.asList("NONE", "BEARER", "BASIC", "HEADER").contains(authType)) {
            throw new IllegalArgumentException("authType 仅支持 NONE / BEARER / BASIC / HEADER");
        }
        String endpoint = trimToNull(str(body.get("endpoint")));
        if (endpoint != null && !endpoint.startsWith("http://") && !endpoint.startsWith("https://")) {
            throw new IllegalArgumentException("endpoint 必须以 http:// 或 https:// 开头");
        }
        List<String> saved = new ArrayList<String>();
        put(scopeType, scopeKey, KEY_ENABLED, String.valueOf(isTrue(body.get("enabled"))), "BOOLEAN", false, operator, saved);
        if (body.containsKey("endpoint")) {
            put(scopeType, scopeKey, KEY_ENDPOINT, endpoint == null ? "" : endpoint, "STRING", false, operator, saved);
        }
        if (body.containsKey("authType")) {
            put(scopeType, scopeKey, KEY_AUTH_TYPE, authType, "STRING", false, operator, saved);
        }
        if (body.containsKey("authToken")) {
            String token = str(body.get("authToken"));
            if (token == null || token.trim().isEmpty() || "******".equals(token.trim())) {
                if (!body.containsKey("authType") || !"NONE".equals(authType)) {
                    // 掩码或空表示不修改既有凭据；仅当切换为 NONE 时清空
                    if (token != null && token.trim().isEmpty()) {
                        put(scopeType, scopeKey, KEY_AUTH_TOKEN, "", "SECRET", true, operator, saved);
                    }
                }
            } else {
                put(scopeType, scopeKey, KEY_AUTH_TOKEN, token.trim(), "SECRET", true, operator, saved);
            }
        }
        put(scopeType, scopeKey, KEY_TIMEOUT_MS, String.valueOf(clamp(parseInt(str(body.get("timeoutMs")), 3000), 200, 60000)), "NUMBER", false, operator, saved);
        put(scopeType, scopeKey, KEY_CACHE_TTL, String.valueOf(clamp(parseInt(str(body.get("cacheTtlSeconds")), 60), 0, 86400)), "NUMBER", false, operator, saved);
        String fallback = trimToNull(str(body.get("fallback")));
        put(scopeType, scopeKey, KEY_FALLBACK, fallback == null ? "KEEP_ASSIGNEE" : fallback.toUpperCase(), "STRING", false, operator, saved);
        cache.clear();
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("scopeType", scopeType);
        result.put("scopeKey", scopeKey);
        result.put("savedKeys", saved);
        result.put("effective", getConfig(systemCode, processKey));
        return result;
    }

    public Map<String, Object> testConnection(Map<String, Object> body) {
        Map<String, Object> req = new LinkedHashMap<String, Object>();
        req.put("systemCode", str(body.get("systemCode")));
        req.put("processKey", str(body.get("processKey")));
        req.put("taskId", strOr(body.get("taskId"), "T-TEST-001"));
        req.put("assignee", strOr(body.get("assignee"), "test-user"));
        req.put("queryTime", new Date().toString());
        return doQuery(req, true);
    }

    /**
     * 查询某办理人的代理人列表；启用且调用成功返回外部列表，失败/未配置按 fallback 降级（默认保持原办理人）。
     */
    public Map<String, Object> queryAgents(String systemCode, String processKey, String taskId, String assignee) {
        Map<String, Object> req = new LinkedHashMap<String, Object>();
        req.put("systemCode", systemCode);
        req.put("processKey", processKey);
        req.put("taskId", taskId);
        req.put("assignee", assignee);
        req.put("queryTime", new Date().toString());
        Map<String, Object> result = doQuery(req, false);
        result.put("assignee", assignee);
        return result;
    }

    private Map<String, Object> doQuery(Map<String, Object> request, boolean force) {
        String systemCode = str(request.get("systemCode"));
        String processKey = str(request.get("processKey"));
        String assignee = str(request.get("assignee"));
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        boolean enabled = Boolean.parseBoolean(configCenter.getValue(KEY_ENABLED, systemCode, processKey, null, "false"));
        if (!enabled && !force) {
            result.put("enabled", false);
            result.put("agents", assignee == null ? new ArrayList<String>() : java.util.Collections.singletonList(assignee));
            result.put("fallback", true);
            result.put("source", "DISABLED");
            return result;
        }
        String endpoint = configCenter.getValue(KEY_ENDPOINT, systemCode, processKey, null, "");
        if (endpoint == null || endpoint.trim().isEmpty()) {
            result.put("success", false);
            result.put("agents", assignee == null ? new ArrayList<String>() : java.util.Collections.singletonList(assignee));
            result.put("fallback", true);
            result.put("source", "FALLBACK");
            result.put("error", "代理查询接口未配置");
            return result;
        }
        int ttl = parseInt(configCenter.getValue(KEY_CACHE_TTL, systemCode, processKey, null, "60"), 60);
        String cacheKey = systemCode + "|" + processKey + "|" + assignee;
        if (!force && ttl > 0) {
            CachedAgents cached = cache.get(cacheKey);
            if (cached != null && cached.expireAt > System.currentTimeMillis()) {
                result.put("success", true);
                result.put("enabled", true);
                result.put("agents", new ArrayList<String>(cached.agents));
                result.put("fallback", false);
                result.put("source", "CACHE");
                return result;
            }
        }
        int timeoutMs = clamp(parseInt(configCenter.getValue(KEY_TIMEOUT_MS, systemCode, processKey, null, "3000"), 3000), 200, 60000);
        String authType = configCenter.getValue(KEY_AUTH_TYPE, systemCode, processKey, null, "NONE");
        String token = configCenter.getValue(KEY_AUTH_TOKEN, systemCode, processKey, null, "");
        String fallbackMode = configCenter.getValue(KEY_FALLBACK, systemCode, processKey, null, "KEEP_ASSIGNEE");
        long start = System.currentTimeMillis();
        boolean success = false;
        String statusCode = null;
        String error = null;
        List<String> agents = new ArrayList<String>();
        try {
            String payload = objectMapper.writeValueAsString(request);
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint.trim()))
                    .timeout(Duration.ofMillis(timeoutMs))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8));
            applyAuth(builder, authType, token);
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(timeoutMs)).build();
            HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            statusCode = String.valueOf(response.statusCode());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                JsonNode root = objectMapper.readTree(response.body() == null ? "{}" : response.body());
                JsonNode data = root.has("data") ? root.get("data") : root;
                JsonNode list = data.isArray() ? data : (data.has("agents") ? data.get("agents") : data.get("data"));
                if (list != null && list.isArray()) {
                    for (JsonNode n : list) {
                        if (n.isTextual()) {
                            agents.add(n.asText());
                        } else if (n.has("agentId")) {
                            agents.add(n.get("agentId").asText());
                        } else if (n.has("id")) {
                            agents.add(n.get("id").asText());
                        }
                    }
                }
                success = true;
            } else {
                error = "HTTP " + response.statusCode();
            }
        } catch (Exception e) {
            error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        }
        long duration = System.currentTimeMillis() - start;
        writeCallLog(systemCode, endpoint, success, statusCode, duration, error);
        if (success) {
            if (ttl > 0) {
                cache.put(cacheKey, new CachedAgents(agents, System.currentTimeMillis() + ttl * 1000L));
            }
            result.put("success", true);
            result.put("enabled", true);
            result.put("agents", agents);
            result.put("fallback", false);
            result.put("source", "EXTERNAL");
            result.put("durationMs", duration);
            return result;
        }
        result.put("success", false);
        result.put("enabled", true);
        result.put("agents", "EMPTY".equalsIgnoreCase(fallbackMode) ? new ArrayList<String>()
                : (assignee == null ? new ArrayList<String>() : java.util.Collections.singletonList(assignee)));
        result.put("fallback", true);
        result.put("fallbackMode", fallbackMode);
        result.put("source", "FALLBACK");
        result.put("error", error);
        result.put("durationMs", duration);
        return result;
    }

    private void applyAuth(HttpRequest.Builder builder, String authType, String token) {
        if (token == null || token.isEmpty() || "NONE".equalsIgnoreCase(authType)) {
            return;
        }
        if ("BEARER".equalsIgnoreCase(authType)) {
            builder.header("Authorization", "Bearer " + token);
        } else if ("BASIC".equalsIgnoreCase(authType)) {
            builder.header("Authorization", "Basic " + Base64.getEncoder().encodeToString(token.getBytes(StandardCharsets.UTF_8)));
        } else if ("HEADER".equalsIgnoreCase(authType)) {
            builder.header("X-API-Key", token);
        }
    }

    private void writeCallLog(String systemCode, String endpoint, boolean success, String statusCode,
                              long duration, String error) {
        try {
            jdbcTemplate.update("INSERT INTO bpm_external_call_log "
                            + "(id, system_code, call_type, target, method, url, success, status_code, duration_ms, error_message, created_at) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(), systemCode, "AGENT", endpoint, "POST",
                    endpoint == null ? null : (endpoint.length() > 500 ? endpoint.substring(0, 500) : endpoint),
                    success ? 1 : 0, statusCode, duration,
                    error == null ? null : (error.length() > 1000 ? error.substring(0, 1000) : error), new Date());
        } catch (Exception ignored) {
            // 审计日志失败不影响主流程
        }
    }

    public List<Map<String, Object>> audit(String systemCode, int limit) {
        StringBuilder sql = new StringBuilder("SELECT * FROM bpm_external_call_log WHERE call_type = 'AGENT'");
        List<Object> args = new ArrayList<Object>();
        if (systemCode != null && !systemCode.trim().isEmpty()) {
            sql.append(" AND system_code = ?");
            args.add(systemCode.trim());
        }
        sql.append(" ORDER BY created_at DESC LIMIT ?");
        args.add(limit <= 0 ? 100 : Math.min(limit, 500));
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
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
        item.put("description", "Q-25 代理查询配置");
        configCenter.upsert(item, operator);
        saved.add(key);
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

    private static class CachedAgents {
        final List<String> agents;
        final long expireAt;

        CachedAgents(List<String> agents, long expireAt) {
            this.agents = agents;
            this.expireAt = expireAt;
        }
    }
}