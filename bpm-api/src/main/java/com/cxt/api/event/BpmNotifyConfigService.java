package com.cxt.api.event;

import com.cxt.api.config.BpmConfigCenterService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 四期 Q-21：待办通知配置服务（模板变量、渠道策略、处理地址、测试发送、失败重试）。
 */
@Service
public class BpmNotifyConfigService {

    public static final String KEY_CHANNELS = "notify.todo.channels";
    public static final String KEY_PROCESS_URL = "notify.todo.processUrl";
    public static final String KEY_RETRY_MAX = "notify.retry.max";
    public static final String KEY_RETRY_INTERVAL = "notify.retry.intervalSeconds";

    private static final List<String> POLICY_SCOPES = Arrays.asList("PROCESS", "SYSTEM", "GLOBAL");
    private static final List<String> POLICY_KEYS = Arrays.asList(
            KEY_CHANNELS, KEY_PROCESS_URL, KEY_RETRY_MAX, KEY_RETRY_INTERVAL);

    private final BpmNotifyServiceImpl notifyService;
    private final BpmConfigCenterService configCenter;
    private final JdbcTemplate jdbcTemplate;

    public BpmNotifyConfigService(BpmNotifyServiceImpl notifyService,
                                  BpmConfigCenterService configCenter,
                                  JdbcTemplate jdbcTemplate) {
        this.notifyService = notifyService;
        this.configCenter = configCenter;
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<Map<String, Object>> templates(String systemCode) {
        return notifyService.listTemplates(systemCode);
    }

    public Map<String, Object> saveTemplate(Map<String, Object> body) {
        return notifyService.saveTemplate(body);
    }

    public List<String> channels() {
        return notifyService.channelNames();
    }

    /** 统一通知策略（待办 + 超时），按 PROCESS > SYSTEM > GLOBAL 逐级覆盖，不支持节点作用域。 */
    public Map<String, Object> getPolicy(String systemCode, String processKey) {
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("systemCode", systemCode);
        result.put("processKey", processKey);
        result.put("channels", parseChannels(configCenter.getValue(KEY_CHANNELS, systemCode, processKey, null,
                "[\"EMAIL\",\"DINGTALK\"]")));
        result.put("processUrl", configCenter.getValue(KEY_PROCESS_URL, systemCode, processKey, null,
                "/task/todo?taskId=${taskId}"));
        result.put("retryMax", parseInt(configCenter.getValue(KEY_RETRY_MAX, systemCode, processKey, null, "3")));
        result.put("retryIntervalSeconds",
                parseInt(configCenter.getValue(KEY_RETRY_INTERVAL, systemCode, processKey, null, "60")));
        Map<String, Object> sources = new LinkedHashMap<String, Object>();
        sources.put("channels", scopeOf(KEY_CHANNELS, systemCode, processKey));
        sources.put("processUrl", scopeOf(KEY_PROCESS_URL, systemCode, processKey));
        sources.put("retryMax", scopeOf(KEY_RETRY_MAX, systemCode, processKey));
        sources.put("retryIntervalSeconds", scopeOf(KEY_RETRY_INTERVAL, systemCode, processKey));
        result.put("sources", sources);
        result.put("availableChannels", notifyService.channelNames());
        return result;
    }

    /** 兼容旧调用：通知策略不再支持节点作用域，nodeId 会被忽略。 */
    public Map<String, Object> getPolicy(String systemCode, String processKey, String nodeId) {
        return getPolicy(systemCode, processKey);
    }

    /** 列出已配置的统一通知策略（可按 PROCESS / SYSTEM / GLOBAL 过滤）。 */
    public List<Map<String, Object>> listPolicies(String scopeType) {
        String scope = null;
        if (notBlank(scopeType)) {
            scope = normalizePolicyScope(scopeType);
        }
        List<Map<String, Object>> rows = configCenter.listItems(scope, null, null);
        Map<String, Map<String, Object>> grouped = new LinkedHashMap<String, Map<String, Object>>();
        for (Map<String, Object> row : rows) {
            String configKey = str(row.get("configKey"));
            if (!POLICY_KEYS.contains(configKey)) {
                continue;
            }
            String rowScope = str(row.get("scopeType"));
            String rowKey = str(row.get("scopeKey"));
            if (!POLICY_SCOPES.contains(rowScope)) {
                continue;
            }
            String groupKey = rowScope + "|" + rowKey;
            Map<String, Object> policy = grouped.get(groupKey);
            if (policy == null) {
                policy = new LinkedHashMap<String, Object>();
                policy.put("scopeType", rowScope);
                policy.put("scopeKey", rowKey);
                policy.put("systemCode", "SYSTEM".equals(rowScope) ? rowKey : null);
                policy.put("processKey", "PROCESS".equals(rowScope) ? rowKey : null);
                policy.put("channels", null);
                policy.put("processUrl", null);
                policy.put("retryMax", null);
                policy.put("retryIntervalSeconds", null);
                policy.put("updatedBy", null);
                policy.put("updatedAt", null);
                grouped.put(groupKey, policy);
            }
            Object value = row.get("value");
            if (KEY_CHANNELS.equals(configKey)) {
                policy.put("channels", parseChannels(value == null ? null : String.valueOf(value)));
            } else if (KEY_PROCESS_URL.equals(configKey)) {
                policy.put("processUrl", value == null ? "" : String.valueOf(value));
            } else if (KEY_RETRY_MAX.equals(configKey)) {
                policy.put("retryMax", parseInt(value == null ? null : String.valueOf(value)));
            } else if (KEY_RETRY_INTERVAL.equals(configKey)) {
                policy.put("retryIntervalSeconds", parseInt(value == null ? null : String.valueOf(value)));
            }
            Object updatedAt = row.get("updatedAt");
            if (updatedAt instanceof java.util.Date
                    && (!(policy.get("updatedAt") instanceof java.util.Date)
                    || ((java.util.Date) updatedAt).after((java.util.Date) policy.get("updatedAt")))) {
                policy.put("updatedAt", updatedAt);
                policy.put("updatedBy", row.get("updatedBy"));
            }
        }
        return new ArrayList<Map<String, Object>>(grouped.values());
    }

    /** 删除某个作用域下的通知策略，删除后自动回退到上层策略。 */
    public boolean deletePolicy(String scopeType, String scopeKey, String operator) {
        String scope = normalizePolicyScope(scopeType);
        String key = "GLOBAL".equals(scope) ? "GLOBAL" : trimToNull(str(scopeKey));
        if (!"GLOBAL".equals(scope) && key == null) {
            throw new IllegalArgumentException(scope + " 作用域必须指定作用域键");
        }
        List<Map<String, Object>> rows = configCenter.listItems(scope, key, null);
        int deleted = 0;
        for (Map<String, Object> row : rows) {
            if (POLICY_KEYS.contains(str(row.get("configKey")))) {
                configCenter.delete(str(row.get("id")), operator);
                deleted++;
            }
        }
        return deleted > 0;
    }

    public Map<String, Object> savePolicy(Map<String, Object> body, String operator) {
        if (body == null) {
            throw new IllegalArgumentException("通知策略请求不能为空");
        }
        String systemCode = trimToNull(str(body.get("systemCode")));
        String processKey = trimToNull(str(body.get("processKey")));
        String scopeType = trimToNull(str(body.get("scopeType")));
        String scopeKey = trimToNull(str(body.get("scopeKey")));
        if (scopeType == null) {
            if (notBlank(str(body.get("nodeId")))) {
                throw new IllegalArgumentException("通知策略不支持节点作用域，仅支持 流程 / 系统 / 全局");
            }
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
        } else {
            scopeType = normalizePolicyScope(scopeType);
            if ("GLOBAL".equals(scopeType)) {
                scopeKey = "GLOBAL";
            } else if (scopeKey == null) {
                if ("PROCESS".equals(scopeType)) {
                    scopeKey = processKey;
                } else {
                    scopeKey = systemCode;
                }
            }
            if (scopeKey == null) {
                throw new IllegalArgumentException(scopeType + " 作用域必须指定作用域键");
            }
        }
        if ("SYSTEM".equals(scopeType)) {
            systemCode = scopeKey;
        } else if ("PROCESS".equals(scopeType)) {
            processKey = scopeKey;
        }
        List<String> saved = new ArrayList<String>();
        if (body.containsKey("channels")) {
            Object ch = body.get("channels");
            StringBuilder csv = new StringBuilder();
            if (ch instanceof Iterable) {
                for (Object o : (Iterable<?>) ch) {
                    if (csv.length() > 0) {
                        csv.append(",");
                    }
                    csv.append(String.valueOf(o).trim().toUpperCase());
                }
            } else if (ch != null) {
                csv.append(String.valueOf(ch).trim().toUpperCase());
            }
            saveItem(scopeType, scopeKey, KEY_CHANNELS, "[" + joinQuoted(csv.toString()) + "]", "JSON", false, operator);
            saved.add(KEY_CHANNELS);
        }
        if (body.containsKey("processUrl")) {
            saveItem(scopeType, scopeKey, KEY_PROCESS_URL, str(body.get("processUrl")), "STRING", false, operator);
            saved.add(KEY_PROCESS_URL);
        }
        if (body.containsKey("retryMax")) {
            int max = parseInt(str(body.get("retryMax")));
            if (max < 0 || max > 20) {
                throw new IllegalArgumentException("retryMax 取值范围 0~20");
            }
            saveItem(scopeType, scopeKey, KEY_RETRY_MAX, String.valueOf(max), "NUMBER", false, operator);
            saved.add(KEY_RETRY_MAX);
        }
        if (body.containsKey("retryIntervalSeconds")) {
            int sec = parseInt(str(body.get("retryIntervalSeconds")));
            if (sec < 1 || sec > 86400) {
                throw new IllegalArgumentException("retryIntervalSeconds 取值范围 1~86400");
            }
            saveItem(scopeType, scopeKey, KEY_RETRY_INTERVAL, String.valueOf(sec), "NUMBER", false, operator);
            saved.add(KEY_RETRY_INTERVAL);
        }
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("scopeType", scopeType);
        result.put("scopeKey", scopeKey);
        result.put("savedKeys", saved);
        result.put("effective", getPolicy(systemCode, processKey));
        return result;
    }

    public Map<String, Object> testSend(Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("测试发送请求不能为空");
        }
        String systemCode = strOr(body.get("systemCode"), "GLOBAL");
        String templateCode = str(body.get("templateCode"));
        String channel = str(body.get("channel"));
        String target = str(body.get("target"));
        String bizId = strOr(body.get("bizId"), "test-" + System.currentTimeMillis());
        BpmNotifyTemplateType templateType = BpmNotifyTemplateType.fromCode(templateCode);
        if (templateType == null) {
            throw new IllegalArgumentException("模板类型不支持：" + templateCode
                    + "，可选值：" + BpmNotifyTemplateType.supportedCodes());
        }
        templateCode = templateType.code();
        String normalizedChannel = BpmNotifyServiceImpl.normalizeChannel(channel);
        if (!notBlank(normalizedChannel)) {
            throw new IllegalArgumentException("channel 不能为空");
        }
        if ("DINGTALK".equals(normalizedChannel) && !notBlank(target)) {
            // 钉钉使用全局群机器人，target 仅作为通知日志中的目标标识。
            target = "默认钉钉群";
        }
        if (!notBlank(target)) {
            throw new IllegalArgumentException("target 不能为空");
        }
        Map<String, Object> variables = new LinkedHashMap<String, Object>();
        variables.put("taskId", "T-TEST-001");
        variables.put("taskName", "测试待办任务");
        variables.put("processName", "测试流程");
        variables.put("assignee", target);
        variables.put("dueDate", "2026-12-31 18:00");
        variables.put("processUrl", "/task/todo?taskId=T-TEST-001");
        Object vars = body.get("variables");
        if (vars instanceof Map) {
            for (Map.Entry<?, ?> e : ((Map<?, ?>) vars).entrySet()) {
                variables.put(String.valueOf(e.getKey()), e.getValue());
            }
        }
        return sendWithVariables(systemCode, templateCode, channel, target, bizId, variables);
    }

    /** 按给定变量直接通过模板发送（供超时通知等内部服务复用）。 */
    public Map<String, Object> sendWithVariables(String systemCode, String templateCode, String channel,
                                                 String target, String bizId, Map<String, ?> variables) {
        return notifyService.send(systemCode, templateCode, channel, target, bizId, variables);
    }

    public List<Map<String, Object>> logs(String systemCode, int limit) {
        return notifyService.logs(systemCode, limit);
    }

    public Map<String, Object> retryLog(String logId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM bpm_notify_log WHERE id = ?", logId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("通知日志不存在：" + logId);
        }
        Map<String, Object> row = rows.get(0);
        return notifyService.sendRendered(
                str(row.get("system_code")),
                str(row.get("template_code")),
                str(row.get("channel")),
                str(row.get("target")),
                str(row.get("biz_id")),
                str(row.get("title")),
                str(row.get("content")),
                null);
    }

    public String processUrl(String systemCode, String processKey, String taskId) {
        String template = configCenter.getValue(KEY_PROCESS_URL, systemCode, processKey, null,
                "/task/todo?taskId=${taskId}");
        return template == null ? "" : template.replace("${taskId}", taskId == null ? "" : taskId);
    }

    /** 兼容旧调用：通知策略不再使用节点作用域，nodeId 会被忽略。 */
    public String processUrl(String systemCode, String processKey, String nodeId, String taskId) {
        return processUrl(systemCode, processKey, taskId);
    }

    private String scopeOf(String key, String systemCode, String processKey) {
        BpmConfigCenterService.EffectiveConfig effective =
                configCenter.resolveEffective(key, systemCode, processKey, null);
        if (effective == null || effective.scopeType == null) {
            return "DEFAULT";
        }
        return effective.scopeType;
    }

    private static String normalizePolicyScope(String scopeType) {
        String normalized = trimToNull(str(scopeType));
        if (normalized == null) {
            throw new IllegalArgumentException("作用域类型不能为空");
        }
        normalized = normalized.toUpperCase();
        if ("NODE".equals(normalized)) {
            throw new IllegalArgumentException("通知策略不支持节点作用域，仅支持 流程 / 系统 / 全局");
        }
        if (!POLICY_SCOPES.contains(normalized)) {
            throw new IllegalArgumentException("作用域类型不支持：" + scopeType + "，可选值：PROCESS、SYSTEM、GLOBAL");
        }
        return normalized;
    }

    private void saveItem(String scopeType, String scopeKey, String key, String value, String type,
                          boolean secret, String operator) {
        Map<String, Object> item = new LinkedHashMap<String, Object>();
        item.put("scopeType", scopeType);
        item.put("scopeKey", scopeKey);
        item.put("configKey", key);
        item.put("value", value == null ? "" : value);
        item.put("valueType", type);
        item.put("secret", secret);
        item.put("enabled", true);
        item.put("description", "Q-21 统一通知策略（待办+超时）");
        configCenter.upsert(item, operator);
    }

    private static String joinQuoted(String csv) {
        if (csv == null || csv.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String part : csv.split(",")) {
            String p = part.trim();
            if (p.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(",");
            }
            sb.append("\"").append(p).append("\"");
        }
        return sb.toString();
    }

    private static List<String> parseChannels(String raw) {
        List<String> result = new ArrayList<String>();
        if (raw == null || raw.trim().isEmpty()) {
            return result;
        }
        String cleaned = raw.replace("[", "").replace("]", "").replace("\"", "");
        for (String part : cleaned.split(",")) {
            String p = part.trim().toUpperCase();
            if (!p.isEmpty()) {
                result.add(p);
            }
        }
        return result;
    }

    private static int parseInt(String raw) {
        try {
            return Integer.parseInt(raw == null ? "0" : raw.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static boolean notBlank(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private static String str(Object value) {
        return value == null ? null : String.valueOf(value).trim();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String strOr(Object value, String defaultValue) {
        String s = str(value);
        return s == null || s.isEmpty() ? defaultValue : s;
    }
}