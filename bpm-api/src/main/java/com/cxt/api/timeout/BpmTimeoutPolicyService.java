package com.cxt.api.timeout;

import com.cxt.api.config.BpmConfigCenterService;
import com.cxt.api.event.BpmNotifyConfigService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 四期 Q-22：超时通知策略配置、默认工作日历自动创建、法定节假日人工/接口同步。
 */
@Service
public class BpmTimeoutPolicyService {

    public static final String KEY_DUE_HOURS = "timeout.policy.dueHours";
    public static final String KEY_REMIND_ENABLED = "timeout.policy.remindEnabled";
    public static final String KEY_REMIND_MAX_COUNT = "timeout.policy.remindMaxCount";
    public static final String KEY_REMIND_INTERVAL = "timeout.policy.remindIntervalMinutes";
    public static final String KEY_ESCALATE_ENABLED = "timeout.policy.escalateEnabled";
    public static final String KEY_ESCALATION_EXPR = "timeout.policy.escalationExpression";
    public static final String KEY_AUTO_PASS_ENABLED = "timeout.policy.autoPassEnabled";
    public static final String KEY_LEADER_API_URL = "timeout.leaderApiUrl";
    public static final String KEY_HOLIDAY_API_URL = "timeout.holiday.apiUrl";

    private final BpmTimeoutServiceImpl timeoutService;
    private final BpmConfigCenterService configCenter;
    private final BpmNotifyConfigService notifyConfigService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public BpmTimeoutPolicyService(BpmTimeoutServiceImpl timeoutService,
                                   BpmConfigCenterService configCenter,
                                   BpmNotifyConfigService notifyConfigService) {
        this.timeoutService = timeoutService;
        this.configCenter = configCenter;
        this.notifyConfigService = notifyConfigService;
    }

    public Map<String, Object> getPolicy(String systemCode, String processKey, String nodeId) {
        Map<String, Object> notifyPolicy = notifyConfigService.getPolicy(systemCode, processKey, nodeId);
        Map<String, Object> policy = new LinkedHashMap<String, Object>();
        policy.put("systemCode", systemCode);
        policy.put("processKey", processKey);
        policy.put("nodeId", nodeId);
        policy.put("dueHours", configCenter.getValue(KEY_DUE_HOURS, systemCode, processKey, nodeId, ""));
        policy.put("remindEnabled", Boolean.parseBoolean(configCenter.getValue(KEY_REMIND_ENABLED, systemCode, processKey, nodeId, "false")));
        policy.put("remindMaxCount", parseInt(configCenter.getValue(KEY_REMIND_MAX_COUNT, systemCode, processKey, nodeId, "0"), 0));
        policy.put("remindIntervalMinutes", parseInt(configCenter.getValue(KEY_REMIND_INTERVAL, systemCode, processKey, nodeId, "60"), 60));
        policy.put("escalateEnabled", Boolean.parseBoolean(configCenter.getValue(KEY_ESCALATE_ENABLED, systemCode, processKey, nodeId, "false")));
        policy.put("escalationExpression", configCenter.getValue(KEY_ESCALATION_EXPR, systemCode, processKey, nodeId, ""));
        policy.put("autoPassEnabled", Boolean.parseBoolean(configCenter.getValue(KEY_AUTO_PASS_ENABLED, systemCode, processKey, nodeId, "false")));
        policy.put("leaderApiUrl", configCenter.getValue(KEY_LEADER_API_URL, systemCode, processKey, nodeId, ""));
        policy.put("channels", notifyPolicy.get("channels"));
        policy.put("processUrl", notifyPolicy.get("processUrl"));
        policy.put("retryMax", notifyPolicy.get("retryMax"));
        policy.put("availableChannels", notifyPolicy.get("availableChannels"));
        return policy;
    }

    public Map<String, Object> savePolicy(Map<String, Object> body, String operator) {
        if (body == null) {
            throw new IllegalArgumentException("超时策略请求不能为空");
        }
        String systemCode = trimToNull(str(body.get("systemCode")));
        String processKey = trimToNull(str(body.get("processKey")));
        String nodeId = trimToNull(str(body.get("nodeId")));
        String scopeType = trimToNull(str(body.get("scopeType")));
        String scopeKey = trimToNull(str(body.get("scopeKey")));
        if (scopeType == null) {
            if (nodeId != null) {
                scopeType = "NODE";
                scopeKey = nodeId;
            } else if (processKey != null) {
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
        List<String> saved = new ArrayList<String>();
        if (body.containsKey("dueHours")) {
            String v = str(body.get("dueHours"));
            if (notBlank(v)) {
                double d;
                try {
                    d = Double.parseDouble(v.trim());
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("dueHours 必须为数字");
                }
                if (d <= 0) {
                    throw new IllegalArgumentException("dueHours 必须大于 0");
                }
                put(scopeType, scopeKey, KEY_DUE_HOURS, String.valueOf(d), "NUMBER", false, operator, saved);
            } else {
                put(scopeType, scopeKey, KEY_DUE_HOURS, "", "NUMBER", false, operator, saved);
            }
        }
        if (body.containsKey("remindEnabled")) {
            put(scopeType, scopeKey, KEY_REMIND_ENABLED, String.valueOf(isTrue(body.get("remindEnabled"))), "BOOLEAN", false, operator, saved);
        }
        if (body.containsKey("remindMaxCount")) {
            int max = parseInt(str(body.get("remindMaxCount")), 0);
            if (max < 0 || max > 100) {
                throw new IllegalArgumentException("remindMaxCount 取值范围 0~100");
            }
            put(scopeType, scopeKey, KEY_REMIND_MAX_COUNT, String.valueOf(max), "NUMBER", false, operator, saved);
        }
        if (body.containsKey("remindIntervalMinutes")) {
            int interval = parseInt(str(body.get("remindIntervalMinutes")), 60);
            if (interval <= 0 || interval > 43200) {
                throw new IllegalArgumentException("remindIntervalMinutes 取值范围 1~43200");
            }
            put(scopeType, scopeKey, KEY_REMIND_INTERVAL, String.valueOf(interval), "NUMBER", false, operator, saved);
        }
        if (body.containsKey("escalateEnabled")) {
            put(scopeType, scopeKey, KEY_ESCALATE_ENABLED, String.valueOf(isTrue(body.get("escalateEnabled"))), "BOOLEAN", false, operator, saved);
        }
        if (body.containsKey("escalationExpression")) {
            put(scopeType, scopeKey, KEY_ESCALATION_EXPR, trimToNull(str(body.get("escalationExpression"))) == null ? "" : str(body.get("escalationExpression")).trim(),
                    "STRING", false, operator, saved);
        }
        if (body.containsKey("autoPassEnabled")) {
            put(scopeType, scopeKey, KEY_AUTO_PASS_ENABLED, String.valueOf(isTrue(body.get("autoPassEnabled"))), "BOOLEAN", false, operator, saved);
        }
        if (body.containsKey("leaderApiUrl")) {
            String url = trimToNull(str(body.get("leaderApiUrl")));
            validateUrl(url, "leaderApiUrl");
            put(scopeType, scopeKey, KEY_LEADER_API_URL, url == null ? "" : url, "STRING", false, operator, saved);
        }
        // 联动 Q-21 通知渠道与处理地址（channels/processUrl 出现时透传保存）
        if (body.containsKey("channels") || body.containsKey("processUrl")) {
            Map<String, Object> notifyBody = new LinkedHashMap<String, Object>();
            notifyBody.put("scopeType", scopeType);
            notifyBody.put("scopeKey", scopeKey);
            notifyBody.put("systemCode", systemCode);
            notifyBody.put("processKey", processKey);
            notifyBody.put("nodeId", nodeId);
            if (body.containsKey("channels")) {
                notifyBody.put("channels", body.get("channels"));
            }
            if (body.containsKey("processUrl")) {
                notifyBody.put("processUrl", body.get("processUrl"));
            }
            notifyConfigService.savePolicy(notifyBody, operator);
        }
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("scopeType", scopeType);
        result.put("scopeKey", scopeKey);
        result.put("savedKeys", saved);
        result.put("effective", getPolicy(systemCode, processKey, nodeId));
        return result;
    }

    /** 确保全局默认工作日历存在（每日 8 工作小时、周一至周五、09:00-12:00 / 13:00-18:00）。 */
    public Map<String, Object> ensureDefaultCalendar(String operator) {
        try {
            return toMap(timeoutService.getActiveCalendar("DEFAULT", "GLOBAL"));
        } catch (IllegalArgumentException missing) {
            BpmTimeoutModels.CalendarSaveRequest req = new BpmTimeoutModels.CalendarSaveRequest();
            req.calendarCode = "DEFAULT";
            req.scope = "GLOBAL";
            req.name = "默认工作日历（周一至周五，8 工作小时/日）";
            req.workdays = "1,2,3,4,5";
            req.morningStart = "09:00";
            req.morningEnd = "12:00";
            req.afternoonStart = "13:00";
            req.afternoonEnd = "18:00";
            req.holidays = new ArrayList<String>();
            req.extraWorkdays = new ArrayList<String>();
            return toMap(timeoutService.saveCalendar(req, operator));
        }
    }

    public Map<String, Object> getCalendarConfig(String calendarCode, String scope, String systemCode) {
        String code = notBlank(calendarCode) ? calendarCode.trim() : "DEFAULT";
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        try {
            result.put("calendar", timeoutService.getActiveCalendar(code, scope));
            result.put("exists", true);
        } catch (IllegalArgumentException e) {
            result.put("exists", false);
            result.put("calendar", null);
        }
        result.put("holidaySource", configCenter.getValue("timeout.holiday.source", systemCode, null, null, "MANUAL"));
        result.put("holidayApiUrl", configCenter.getValue(KEY_HOLIDAY_API_URL, systemCode, null, null, ""));
        return result;
    }

    public Map<String, Object> syncHolidays(Map<String, Object> body, String operator) {
        if (body == null) {
            throw new IllegalArgumentException("节假日同步请求不能为空");
        }
        String code = notBlank(str(body.get("calendarCode"))) ? str(body.get("calendarCode")).trim() : "DEFAULT";
        String scope = notBlank(str(body.get("scope"))) ? str(body.get("scope")).trim() : "GLOBAL";
        String systemCode = trimToNull(str(body.get("systemCode")));
        String year = trimToNull(str(body.get("year")));
        String source = notBlank(str(body.get("source"))) ? str(body.get("source")).trim().toUpperCase() : "MANUAL";
        if (!"MANUAL".equals(source) && !"API".equals(source)) {
            throw new IllegalArgumentException("source 仅支持 MANUAL / API");
        }
        List<String> holidays = stringList(body.get("holidays"));
        List<String> extraWorkdays = stringList(body.get("extraWorkdays"));
        if ("API".equals(source)) {
            String apiUrl = configCenter.getValue(KEY_HOLIDAY_API_URL, systemCode, null, null, null);
            if (!notBlank(apiUrl)) {
                throw new IllegalArgumentException("未配置法定节假日同步接口地址 timeout.holiday.apiUrl");
            }
            if (notBlank(year)) {
                apiUrl = apiUrl + (apiUrl.contains("?") ? "&" : "?") + "year=" + year.trim();
            }
            try {
                HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
                HttpRequest request = HttpRequest.newBuilder().uri(URI.create(apiUrl))
                        .timeout(Duration.ofSeconds(5)).header("Accept", "application/json").GET().build();
                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    throw new IllegalStateException("节假日接口返回 HTTP " + response.statusCode());
                }
                JsonNode root = objectMapper.readTree(response.body());
                JsonNode data = root.has("data") ? root.get("data") : root;
                holidays = jsonArray(data, "holidays");
                extraWorkdays = jsonArray(data, "extraWorkdays");
            } catch (IllegalArgumentException | IllegalStateException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalArgumentException("节假日接口同步失败：" + e.getMessage());
            }
        }
        Map<String, Object> existing;
        try {
            existing = toMap(timeoutService.getActiveCalendar(code, scope));
        } catch (IllegalArgumentException missing) {
            // 日历不存在时按默认工作日历参数创建当前指定编码的日历（避免强制覆盖 DEFAULT）
            BpmTimeoutModels.CalendarSaveRequest create = new BpmTimeoutModels.CalendarSaveRequest();
            create.calendarCode = code;
            create.scope = scope;
            create.name = "默认工作日历（周一至周五，8 工作小时/日）";
            create.workdays = "1,2,3,4,5";
            create.morningStart = "09:00";
            create.morningEnd = "12:00";
            create.afternoonStart = "13:00";
            create.afternoonEnd = "18:00";
            create.holidays = new ArrayList<String>();
            create.extraWorkdays = new ArrayList<String>();
            existing = toMap(timeoutService.saveCalendar(create, operator));
        }
        BpmTimeoutModels.CalendarSaveRequest req = new BpmTimeoutModels.CalendarSaveRequest();
        req.calendarCode = code;
        req.scope = scope;
        req.name = strOr(existing.get("name"), code);
        req.workdays = strOr(existing.get("workdays"), "1,2,3,4,5");
        req.morningStart = strOr(existing.get("morningStart"), "09:00");
        req.morningEnd = strOr(existing.get("morningEnd"), "12:00");
        req.afternoonStart = strOr(existing.get("afternoonStart"), "13:00");
        req.afternoonEnd = strOr(existing.get("afternoonEnd"), "18:00");
        req.holidays = holidays;
        req.extraWorkdays = extraWorkdays;
        Map<String, Object> saved = toMap(timeoutService.saveCalendar(req, operator));
        // 记录来源配置（GLOBAL/SYSTEM 作用域）
        Map<String, Object> srcItem = new LinkedHashMap<String, Object>();
        srcItem.put("scopeType", notBlank(systemCode) ? "SYSTEM" : "GLOBAL");
        srcItem.put("scopeKey", notBlank(systemCode) ? systemCode : "GLOBAL");
        srcItem.put("configKey", "timeout.holiday.source");
        srcItem.put("value", source);
        srcItem.put("valueType", "STRING");
        srcItem.put("enabled", true);
        srcItem.put("description", "Q-22 节假日来源");
        configCenter.upsert(srcItem, operator);
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("source", source);
        result.put("calendar", saved);
        return result;
    }

    public Map<String, Object> saveHolidaySource(Map<String, Object> body, String operator) {
        if (body == null) {
            throw new IllegalArgumentException("节假日来源配置不能为空");
        }
        String systemCode = trimToNull(str(body.get("systemCode")));
        String source = notBlank(str(body.get("source"))) ? str(body.get("source")).trim().toUpperCase() : "MANUAL";
        if (!"MANUAL".equals(source) && !"API".equals(source)) {
            throw new IllegalArgumentException("source 仅支持 MANUAL / API");
        }
        String apiUrl = trimToNull(str(body.get("apiUrl")));
        validateUrl(apiUrl, "apiUrl");
        String scopeType = systemCode == null ? "GLOBAL" : "SYSTEM";
        String scopeKey = systemCode == null ? "GLOBAL" : systemCode;
        put(scopeType, scopeKey, "timeout.holiday.source", source, "STRING", false, operator, new ArrayList<String>());
        put(scopeType, scopeKey, KEY_HOLIDAY_API_URL, apiUrl == null ? "" : apiUrl, "STRING", false, operator, new ArrayList<String>());
        return getCalendarConfig("DEFAULT", "GLOBAL", systemCode);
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
        item.put("description", "Q-22 超时策略");
        configCenter.upsert(item, operator);
        saved.add(key);
    }

    private static Map<String, Object> toMap(BpmTimeoutModels.CalendarVo vo) {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        map.put("id", vo.id);
        map.put("calendarCode", vo.calendarCode);
        map.put("scope", vo.scope);
        map.put("name", vo.name);
        map.put("version", vo.version);
        map.put("workdays", vo.workdays);
        map.put("morningStart", vo.morningStart);
        map.put("morningEnd", vo.morningEnd);
        map.put("afternoonStart", vo.afternoonStart);
        map.put("afternoonEnd", vo.afternoonEnd);
        map.put("holidays", vo.holidays);
        map.put("extraWorkdays", vo.extraWorkdays);
        map.put("status", vo.status);
        return map;
    }

    private static List<String> jsonArray(JsonNode data, String field) {
        List<String> list = new ArrayList<String>();
        if (data == null || !data.has(field)) {
            return list;
        }
        JsonNode node = data.get(field);
        if (node.isArray()) {
            for (JsonNode n : node) {
                if (n != null && !n.isNull()) {
                    list.add(n.asText());
                }
            }
        }
        return list;
    }

    private static List<String> stringList(Object value) {
        List<String> list = new ArrayList<String>();
        if (value instanceof Iterable) {
            for (Object o : (Iterable<?>) value) {
                if (o != null && !String.valueOf(o).trim().isEmpty()) {
                    list.add(String.valueOf(o).trim());
                }
            }
        } else if (value instanceof String) {
            for (String part : ((String) value).split(",")) {
                if (!part.trim().isEmpty()) {
                    list.add(part.trim());
                }
            }
        }
        return list;
    }

    private static void validateUrl(String url, String field) {
        if (url != null && !url.startsWith("http://") && !url.startsWith("https://")) {
            throw new IllegalArgumentException(field + " 必须以 http:// 或 https:// 开头");
        }
    }

    private static int parseInt(String raw, int defaultValue) {
        try {
            return Integer.parseInt(raw == null ? "" : raw.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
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