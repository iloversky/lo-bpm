package com.cxt.api.timeout;

import com.cxt.api.config.BpmConfigCenterService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.FlowElement;
import org.flowable.bpmn.model.Process;
import org.flowable.bpmn.model.SubProcess;
import org.flowable.bpmn.model.UserTask;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.repository.ProcessDefinition;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 四期 Q-22（超时配置重构）：超时策略、工作日历与法定节假日。
 *
 * <p>超时策略仍落在配置中心（NODE &gt; PROCESS &gt; SYSTEM &gt; GLOBAL 逐字段解析），
 * 节点作用域使用 {@code processKey:nodeId} 组合键，避免不同流程的同名节点互相覆盖。
 * 管理端提供列表、保存、删除、生效预览与流程节点查询能力。</p>
 */
@Service
public class BpmTimeoutPolicyService {

    public static final String KEY_DUE_HOURS = "timeout.policy.dueHours";
    public static final String KEY_REMIND_ENABLED = "timeout.policy.remindEnabled";
    public static final String KEY_REMIND_MAX_COUNT = "timeout.policy.remindMaxCount";
    public static final String KEY_REMIND_INTERVAL = "timeout.policy.remindIntervalMinutes";
    public static final String KEY_ESCALATE_ENABLED = "timeout.policy.escalateEnabled";
    public static final String KEY_ESCALATION_EXPR = "timeout.policy.escalationExpression";
    public static final String KEY_ESCALATE_TYPE = "timeout.policy.escalateType";
    public static final String KEY_ESCALATE_TARGET = "timeout.policy.escalateTarget";
    public static final String KEY_ESCALATE_LEVEL = "timeout.policy.escalateLevel";
    public static final String KEY_AUTO_PASS_ENABLED = "timeout.policy.autoPassEnabled";
    public static final String KEY_LEADER_API_URL = "timeout.leaderApiUrl";
    public static final String KEY_HOLIDAY_SOURCE = "timeout.holiday.source";
    public static final String KEY_HOLIDAY_API_URL = "timeout.holiday.apiUrl";

    private static final List<String> POLICY_KEYS = Arrays.asList(
            KEY_DUE_HOURS, KEY_REMIND_ENABLED, KEY_REMIND_MAX_COUNT, KEY_REMIND_INTERVAL,
            KEY_ESCALATE_ENABLED, KEY_ESCALATE_TYPE, KEY_ESCALATE_TARGET, KEY_ESCALATE_LEVEL,
            KEY_AUTO_PASS_ENABLED, KEY_ESCALATION_EXPR);

    private static final String SCOPE_NODE = "NODE";
    private static final String SCOPE_PROCESS = "PROCESS";
    private static final String SCOPE_SYSTEM = "SYSTEM";
    private static final String SCOPE_GLOBAL = "GLOBAL";

    private final BpmTimeoutServiceImpl timeoutService;
    private final BpmConfigCenterService configCenter;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired(required = false)
    private RepositoryService repositoryService;

    public BpmTimeoutPolicyService(BpmTimeoutServiceImpl timeoutService,
                                   BpmConfigCenterService configCenter,
                                   JdbcTemplate jdbcTemplate) {
        this.timeoutService = timeoutService;
        this.configCenter = configCenter;
        this.jdbcTemplate = jdbcTemplate;
    }

    // ---------------------------------------------------------------------
    // 超时策略：生效解析
    // ---------------------------------------------------------------------

    /**
     * 返回指定业务系统 / 流程 / 节点的最终生效策略（含每个字段的来源作用域）。
     */
    public Map<String, Object> getPolicy(String systemCode, String processKey, String nodeId) {
        String sys = trimToNull(systemCode);
        String proc = trimToNull(processKey);
        String node = trimToNull(nodeId);
        String nodeScopeKey = nodeScopeKey(proc, node);

        Map<String, Object> sources = new LinkedHashMap<String, Object>();
        Map<String, Object> values = new LinkedHashMap<String, Object>();
        values.put("dueHours", resolveValue(KEY_DUE_HOURS, sys, proc, nodeScopeKey, "", sources, "dueHours"));
        values.put("remindEnabled", Boolean.parseBoolean(resolveValue(KEY_REMIND_ENABLED, sys, proc, nodeScopeKey,
                "false", sources, "remindEnabled")));
        values.put("remindMaxCount", parseInt(resolveValue(KEY_REMIND_MAX_COUNT, sys, proc, nodeScopeKey,
                "0", sources, "remindMaxCount"), 0));
        values.put("remindIntervalMinutes", parseInt(resolveValue(KEY_REMIND_INTERVAL, sys, proc, nodeScopeKey,
                "60", sources, "remindIntervalMinutes"), 60));
        values.put("escalateEnabled", Boolean.parseBoolean(resolveValue(KEY_ESCALATE_ENABLED, sys, proc, nodeScopeKey,
                "false", sources, "escalateEnabled")));
        values.put("escalateType", defaultIfBlank(resolveValue(KEY_ESCALATE_TYPE, sys, proc, nodeScopeKey,
                "", sources, "escalateType"), "leader"));
        values.put("escalateTarget", resolveValue(KEY_ESCALATE_TARGET, sys, proc, nodeScopeKey,
                "", sources, "escalateTarget"));
        values.put("escalateLevel", parseInt(resolveValue(KEY_ESCALATE_LEVEL, sys, proc, nodeScopeKey,
                "1", sources, "escalateLevel"), 1));
        // 到期自动跳过仅节点策略允许读取和配置，避免流程/系统/全局误开启。
        String autoSkip = node == null ? null
                : resolveNodeOnlyValue(KEY_AUTO_PASS_ENABLED, proc, nodeScopeKey, "false", sources, "autoSkipEnabled");
        values.put("autoSkipEnabled", Boolean.parseBoolean(autoSkip == null ? "false" : autoSkip));

        Map<String, Object> policy = new LinkedHashMap<String, Object>();
        policy.put("systemCode", sys);
        policy.put("processKey", proc);
        policy.put("nodeId", node);
        policy.putAll(values);
        policy.put("sources", sources);
        return policy;
    }

    private String resolveValue(String key, String systemCode, String processKey, String nodeScopeKey,
                                String defaultValue, Map<String, Object> sources, String sourceField) {
        BpmConfigCenterService.EffectiveConfig effective =
                configCenter.resolveEffective(key, systemCode, processKey, nodeScopeKey);
        if (effective == null || effective.rawValue == null || effective.rawValue.trim().isEmpty()) {
            sources.put(sourceField, "DEFAULT");
            return defaultValue;
        }
        sources.put(sourceField, effective.scopeType);
        return effective.rawValue;
    }

    private String resolveNodeOnlyValue(String key, String processKey, String nodeScopeKey,
                                        String defaultValue, Map<String, Object> sources, String sourceField) {
        if (processKey == null || nodeScopeKey == null) {
            sources.put(sourceField, "DEFAULT");
            return defaultValue;
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT config_value FROM bpm_config_item WHERE scope_type = 'NODE' AND scope_key = ? "
                        + "AND config_key = ? AND enabled = 1", nodeScopeKey, key);
        if (rows.isEmpty()) {
            sources.put(sourceField, "DEFAULT");
            return defaultValue;
        }
        sources.put(sourceField, SCOPE_NODE);
        Object value = rows.get(0).get("config_value");
        return value == null ? defaultValue : String.valueOf(value);
    }

    // ---------------------------------------------------------------------
    // 超时策略：列表 / 保存 / 删除
    // ---------------------------------------------------------------------

    public List<Map<String, Object>> listPolicies(String scopeType, String systemCode, String processKey) {
        Map<String, Map<String, Object>> systemByCode = loadSystemsByCode();
        Map<String, Map<String, Object>> processByKey = loadProcessesByKey();

        // scopeType|scopeKey -> policy
        Map<String, Map<String, Object>> grouped = new LinkedHashMap<String, Map<String, Object>>();
        List<Map<String, Object>> items = configCenter.listItems(null, null, "timeout.policy.");
        for (Map<String, Object> item : items) {
            String configKey = str(item.get("config_key"));
            if (!POLICY_KEYS.contains(configKey)) {
                continue;
            }
            String st = upper(str(item.get("scope_type")));
            String sk = str(item.get("scope_key"));
            if (st == null || sk == null) {
                continue;
            }
            String groupKey = st + "|" + sk;
            Map<String, Object> policy = grouped.get(groupKey);
            if (policy == null) {
                policy = new LinkedHashMap<String, Object>();
                policy.put("policyId", groupKey);
                policy.put("scopeType", st);
                policy.put("scopeKey", sk);
                policy.put("systemCode", "");
                policy.put("processKey", "");
                policy.put("nodeId", "");
                policy.put("updatedAt", null);
                policy.put("updatedBy", null);
                applyDefaults(policy);
                grouped.put(groupKey, policy);
            }
            applyItemValue(policy, configKey, str(item.get("config_value")));
            Object updatedAt = item.get("updated_at");
            Object currentUpdated = policy.get("updatedAt");
            if (updatedAt != null && (currentUpdated == null
                    || compareDateText(String.valueOf(updatedAt), String.valueOf(currentUpdated)) > 0)) {
                policy.put("updatedAt", String.valueOf(updatedAt));
                policy.put("updatedBy", item.get("updated_by"));
            }
        }

        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        String filterScope = upper(trimToNull(scopeType));
        String filterSystem = trimToNull(systemCode);
        String filterProcess = trimToNull(processKey);
        for (Map<String, Object> policy : grouped.values()) {
            String st = str(policy.get("scopeType"));
            String sk = str(policy.get("scopeKey"));
            if (SCOPE_SYSTEM.equals(st)) {
                policy.put("systemCode", sk);
            } else if (SCOPE_GLOBAL.equals(st)) {
                policy.put("systemCode", SCOPE_GLOBAL);
            } else if (SCOPE_PROCESS.equals(st)) {
                policy.put("processKey", sk);
                Map<String, Object> proc = processByKey.get(sk);
                if (proc != null) {
                    policy.put("systemCode", proc.get("systemCode"));
                    policy.put("processName", proc.get("processName"));
                    policy.put("systemName", proc.get("systemName"));
                }
            } else if (SCOPE_NODE.equals(st)) {
                int idx = sk == null ? -1 : sk.indexOf(':');
                if (idx > 0) {
                    String procKey = sk.substring(0, idx);
                    String nodeId = sk.substring(idx + 1);
                    policy.put("processKey", procKey);
                    policy.put("nodeId", nodeId);
                    Map<String, Object> proc = processByKey.get(procKey);
                    if (proc != null) {
                        policy.put("systemCode", proc.get("systemCode"));
                        policy.put("processName", proc.get("processName"));
                        policy.put("systemName", proc.get("systemName"));
                    }
                } else {
                    policy.put("nodeId", sk);
                }
            }
            enrichDisplayNames(policy, systemByCode, processByKey);
            if (filterScope != null && !filterScope.equals(st)) {
                continue;
            }
            if (filterSystem != null && !filterSystem.equals(str(policy.get("systemCode")))) {
                continue;
            }
            if (filterProcess != null && !filterProcess.equals(str(policy.get("processKey")))) {
                continue;
            }
            result.add(policy);
        }
        Collections.sort(result, new Comparator<Map<String, Object>>() {
            @Override
            public int compare(Map<String, Object> a, Map<String, Object> b) {
                int order = scopeOrder(str(a.get("scopeType"))) - scopeOrder(str(b.get("scopeType")));
                if (order != 0) {
                    return order;
                }
                int cmp = strOrEmpty(a.get("systemName")).compareTo(strOrEmpty(b.get("systemName")));
                if (cmp != 0) {
                    return cmp;
                }
                cmp = strOrEmpty(a.get("processName")).compareTo(strOrEmpty(b.get("processName")));
                if (cmp != 0) {
                    return cmp;
                }
                return strOrEmpty(a.get("nodeName")).compareTo(strOrEmpty(b.get("nodeName")));
            }
        });
        return result;
    }

    public Map<String, Object> savePolicy(Map<String, Object> body, String operator) {
        if (body == null) {
            throw new IllegalArgumentException("超时策略请求不能为空");
        }
        String systemCode = trimToNull(str(body.get("systemCode")));
        String processKey = trimToNull(str(body.get("processKey")));
        String nodeId = trimToNull(str(body.get("nodeId")));
        String scopeType = upper(trimToNull(str(body.get("scopeType"))));
        if (scopeType == null) {
            if (nodeId != null) {
                scopeType = SCOPE_NODE;
            } else if (processKey != null) {
                scopeType = SCOPE_PROCESS;
            } else if (systemCode != null && !SCOPE_GLOBAL.equalsIgnoreCase(systemCode)) {
                scopeType = SCOPE_SYSTEM;
            } else {
                scopeType = SCOPE_GLOBAL;
            }
        }
        if (!Arrays.asList(SCOPE_NODE, SCOPE_PROCESS, SCOPE_SYSTEM, SCOPE_GLOBAL).contains(scopeType)) {
            throw new IllegalArgumentException("scopeType 仅支持 NODE / PROCESS / SYSTEM / GLOBAL");
        }

        String scopeKey;
        if (SCOPE_NODE.equals(scopeType)) {
            if (processKey == null || nodeId == null) {
                throw new IllegalArgumentException("节点策略必须选择流程模板与节点");
            }
            scopeKey = nodeScopeKey(processKey, nodeId);
        } else if (SCOPE_PROCESS.equals(scopeType)) {
            if (processKey == null) {
                throw new IllegalArgumentException("流程策略必须选择流程模板");
            }
            scopeKey = processKey;
        } else if (SCOPE_SYSTEM.equals(scopeType)) {
            if (systemCode == null || SCOPE_GLOBAL.equalsIgnoreCase(systemCode)) {
                throw new IllegalArgumentException("系统策略必须选择业务系统");
            }
            scopeKey = systemCode;
        } else {
            scopeKey = SCOPE_GLOBAL;
            systemCode = SCOPE_GLOBAL;
            processKey = null;
            nodeId = null;
        }

        Map<String, String> values = new LinkedHashMap<String, String>();
        Map<String, String> types = new LinkedHashMap<String, String>();

        if (body.containsKey("dueHours")) {
            String v = trimToNull(str(body.get("dueHours")));
            if (v != null) {
                double d;
                try {
                    d = Double.parseDouble(v);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("到期工时必须为数字");
                }
                if (d <= 0 || d > 100000) {
                    throw new IllegalArgumentException("到期工时必须大于 0");
                }
                values.put(KEY_DUE_HOURS, String.valueOf(d));
                types.put(KEY_DUE_HOURS, "NUMBER");
            }
        }
        putBooleanIfPresent(body, "remindEnabled", KEY_REMIND_ENABLED, values, types);
        if (body.containsKey("remindMaxCount")) {
            String v = trimToNull(str(body.get("remindMaxCount")));
            if (v != null) {
                int max = parseIntStrict(v, "最大提醒次数");
                if (max < 0 || max > 100) {
                    throw new IllegalArgumentException("最大提醒次数取值范围 0~100");
                }
                values.put(KEY_REMIND_MAX_COUNT, String.valueOf(max));
                types.put(KEY_REMIND_MAX_COUNT, "NUMBER");
            }
        }
        if (body.containsKey("remindIntervalMinutes")) {
            String v = trimToNull(str(body.get("remindIntervalMinutes")));
            if (v != null) {
                int interval = parseIntStrict(v, "提醒间隔");
                if (interval <= 0 || interval > 43200) {
                    throw new IllegalArgumentException("提醒间隔取值范围 1~43200 分钟");
                }
                values.put(KEY_REMIND_INTERVAL, String.valueOf(interval));
                types.put(KEY_REMIND_INTERVAL, "NUMBER");
            }
        }
        putBooleanIfPresent(body, "escalateEnabled", KEY_ESCALATE_ENABLED, values, types);
        if (body.containsKey("escalateType")) {
            String v = trimToNull(str(body.get("escalateType")));
            if (v != null) {
                if (!Arrays.asList("leader", "user", "role").contains(v)) {
                    throw new IllegalArgumentException("升级对象仅支持 leader / user / role");
                }
                values.put(KEY_ESCALATE_TYPE, v);
                types.put(KEY_ESCALATE_TYPE, "STRING");
            }
        }
        if (body.containsKey("escalateTarget")) {
            String v = trimToNull(str(body.get("escalateTarget")));
            if (v != null) {
                values.put(KEY_ESCALATE_TARGET, v);
                types.put(KEY_ESCALATE_TARGET, "STRING");
            }
        }
        if (body.containsKey("escalateLevel")) {
            String v = trimToNull(str(body.get("escalateLevel")));
            if (v != null) {
                int level = parseIntStrict(v, "向上层级");
                if (level < 1 || level > 20) {
                    throw new IllegalArgumentException("向上层级取值范围 1~20");
                }
                values.put(KEY_ESCALATE_LEVEL, String.valueOf(level));
                types.put(KEY_ESCALATE_LEVEL, "NUMBER");
            }
        }
        Object escalateEnabledRaw = body.containsKey("escalateEnabled") ? body.get("escalateEnabled")
                : (body.containsKey("escalateType") || body.containsKey("escalateTarget"));
        if (isTrue(escalateEnabledRaw)) {
            String type = values.containsKey(KEY_ESCALATE_TYPE) ? values.get(KEY_ESCALATE_TYPE)
                    : defaultIfBlank(resolveValue(KEY_ESCALATE_TYPE, systemCode, processKey, nodeScopeKey(processKey, nodeId),
                    "", new LinkedHashMap<String, Object>(), "escalateType"), "leader");
            if (("user".equals(type) || "role".equals(type))
                    && !values.containsKey(KEY_ESCALATE_TARGET)
                    && trimToNull(str(body.get("escalateTarget"))) == null) {
                throw new IllegalArgumentException("升级对象为指定人员/角色时必须填写目标");
            }
        }

        Object autoSkipRaw = body.containsKey("autoSkipEnabled") ? body.get("autoSkipEnabled") : body.get("autoPassEnabled");
        if (autoSkipRaw != null && !SCOPE_NODE.equals(scopeType) && isTrue(autoSkipRaw)) {
            throw new IllegalArgumentException("到期自动跳过仅节点策略支持");
        }

        List<String> savedKeys = new ArrayList<String>();
        for (Map.Entry<String, String> entry : values.entrySet()) {
            upsert(scopeType, scopeKey, entry.getKey(), entry.getValue(), types.get(entry.getKey()), operator);
            savedKeys.add(entry.getKey());
        }
        // 未填写/清空的字段删除当前作用域记录，回退继承上层。
        for (String key : fieldKeysForScope(scopeType)) {
            if (!values.containsKey(key) && shouldDeleteAbsent(body, key)) {
                deleteKey(scopeType, scopeKey, key, operator);
            }
        }
        if (SCOPE_NODE.equals(scopeType) && autoSkipRaw != null) {
            String autoKey = KEY_AUTO_PASS_ENABLED;
            if (isTrue(autoSkipRaw)) {
                upsert(scopeType, scopeKey, autoKey, "true", "BOOLEAN", operator);
                savedKeys.add(autoKey);
            } else {
                deleteKey(scopeType, scopeKey, autoKey, operator);
            }
        }
        // 结构化升级字段保存后清理旧的手写表达式；不再使用的领导接口地址一并清理。
        if (SCOPE_NODE.equals(scopeType) || SCOPE_PROCESS.equals(scopeType) || SCOPE_SYSTEM.equals(scopeType)
                || SCOPE_GLOBAL.equals(scopeType)) {
            deleteKey(scopeType, scopeKey, KEY_ESCALATION_EXPR, operator);
            deleteKey(scopeType, scopeKey, KEY_LEADER_API_URL, operator);
        }

        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("scopeType", scopeType);
        result.put("scopeKey", scopeKey);
        result.put("savedKeys", savedKeys);
        result.put("effective", getPolicy(systemCode, processKey, nodeId));
        return result;
    }

    public boolean deletePolicy(String scopeType, String scopeKey, String operator) {
        String st = upper(trimToNull(scopeType));
        String sk = trimToNull(scopeKey);
        if (st == null || sk == null) {
            throw new IllegalArgumentException("scopeType 与 scopeKey 不能为空");
        }
        List<Map<String, Object>> items = configCenter.listItems(st, sk, "timeout.policy.");
        boolean deleted = false;
        for (Map<String, Object> item : items) {
            String id = trimToNull(str(item.get("id")));
            if (id == null) {
                continue;
            }
            deleted = configCenter.delete(id, operator) || deleted;
        }
        return deleted;
    }

    public List<Map<String, Object>> listProcessNodes(String processKey) {
        String key = trimToNull(processKey);
        if (key == null) {
            throw new IllegalArgumentException("processKey 不能为空");
        }
        List<Map<String, Object>> nodes = new ArrayList<Map<String, Object>>();
        if (repositoryService == null) {
            return nodes;
        }
        ProcessDefinition definition = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey(key).latestVersion().singleResult();
        if (definition == null) {
            return nodes;
        }
        BpmnModel model = repositoryService.getBpmnModel(definition.getId());
        if (model == null || model.getProcesses() == null) {
            return nodes;
        }
        Set<String> seen = new LinkedHashSet<String>();
        for (Process process : model.getProcesses()) {
            if (process == null) {
                continue;
            }
            collectUserTasks(process.getFlowElements(), nodes, seen);
        }
        return nodes;
    }

    private void collectUserTasks(java.util.Collection<FlowElement> elements, List<Map<String, Object>> nodes,
                                  Set<String> seen) {
        if (elements == null) {
            return;
        }
        for (FlowElement element : elements) {
            if (element instanceof UserTask) {
                UserTask task = (UserTask) element;
                String id = trimToNull(task.getId());
                if (id != null && seen.add(id)) {
                    Map<String, Object> node = new LinkedHashMap<String, Object>();
                    node.put("nodeId", id);
                    String name = trimToNull(task.getName());
                    node.put("nodeName", name == null ? id : name);
                    nodes.add(node);
                }
            }
            if (element instanceof SubProcess) {
                collectUserTasks(((SubProcess) element).getFlowElements(), nodes, seen);
            }
        }
    }

    // ---------------------------------------------------------------------
    // 工作日历与节假日
    // ---------------------------------------------------------------------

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
        result.put("holidaySource", configCenter.getValue(KEY_HOLIDAY_SOURCE, systemCode, null, null, "MANUAL"));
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
        Map<String, Object> srcItem = new LinkedHashMap<String, Object>();
        srcItem.put("scopeType", notBlank(systemCode) ? SCOPE_SYSTEM : SCOPE_GLOBAL);
        srcItem.put("scopeKey", notBlank(systemCode) ? systemCode : SCOPE_GLOBAL);
        srcItem.put("configKey", KEY_HOLIDAY_SOURCE);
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
        String scopeType = systemCode == null ? SCOPE_GLOBAL : SCOPE_SYSTEM;
        String scopeKey = systemCode == null ? SCOPE_GLOBAL : systemCode;
        upsert(scopeType, scopeKey, KEY_HOLIDAY_SOURCE, source, "STRING", operator);
        upsert(scopeType, scopeKey, KEY_HOLIDAY_API_URL, apiUrl == null ? "" : apiUrl, "STRING", operator);
        return getCalendarConfig("DEFAULT", "GLOBAL", systemCode);
    }

    // ---------------------------------------------------------------------
    // 内部工具
    // ---------------------------------------------------------------------

    private void applyDefaults(Map<String, Object> policy) {
        policy.put("dueHours", "");
        policy.put("remindEnabled", false);
        policy.put("remindMaxCount", 0);
        policy.put("remindIntervalMinutes", 60);
        policy.put("escalateEnabled", false);
        policy.put("escalateType", "leader");
        policy.put("escalateTarget", "");
        policy.put("escalateLevel", 1);
        policy.put("autoSkipEnabled", null);
        policy.put("nodeName", "");
        policy.put("processName", "");
        policy.put("systemName", "");
    }

    private void applyItemValue(Map<String, Object> policy, String configKey, String value) {
        if (value == null) {
            return;
        }
        if (KEY_DUE_HOURS.equals(configKey)) {
            policy.put("dueHours", value.trim());
        } else if (KEY_REMIND_ENABLED.equals(configKey)) {
            policy.put("remindEnabled", Boolean.parseBoolean(value));
        } else if (KEY_REMIND_MAX_COUNT.equals(configKey)) {
            policy.put("remindMaxCount", parseInt(value, 0));
        } else if (KEY_REMIND_INTERVAL.equals(configKey)) {
            policy.put("remindIntervalMinutes", parseInt(value, 60));
        } else if (KEY_ESCALATE_ENABLED.equals(configKey)) {
            policy.put("escalateEnabled", Boolean.parseBoolean(value));
        } else if (KEY_ESCALATE_TYPE.equals(configKey)) {
            policy.put("escalateType", defaultIfBlank(value, "leader"));
        } else if (KEY_ESCALATE_TARGET.equals(configKey)) {
            policy.put("escalateTarget", value);
        } else if (KEY_ESCALATE_LEVEL.equals(configKey)) {
            policy.put("escalateLevel", parseInt(value, 1));
        } else if (KEY_AUTO_PASS_ENABLED.equals(configKey)) {
            policy.put("autoSkipEnabled", Boolean.parseBoolean(value));
        } else if (KEY_ESCALATION_EXPR.equals(configKey)) {
            // 兼容旧数据：没有结构化类型时，按表达式前缀回填展示字段。
            if (!policy.containsKey(KEY_ESCALATE_TYPE)) {
                String expr = value.trim();
                if (expr.startsWith("user:")) {
                    policy.put("escalateType", "user");
                    policy.put("escalateTarget", expr.substring(5));
                } else if (expr.startsWith("role:")) {
                    policy.put("escalateType", "role");
                    policy.put("escalateTarget", expr.substring(5));
                } else {
                    policy.put("escalateType", "leader");
                }
            }
        }
    }

    private void enrichDisplayNames(Map<String, Object> policy,
                                    Map<String, Map<String, Object>> systemByCode,
                                    Map<String, Map<String, Object>> processByKey) {
        if (SCOPE_GLOBAL.equals(str(policy.get("scopeType")))) {
            policy.put("systemCode", SCOPE_GLOBAL);
            policy.put("systemName", "全局");
            policy.put("processName", "");
            policy.put("nodeName", "");
            return;
        }
        String systemCode = str(policy.get("systemCode"));
        Map<String, Object> system = systemCode == null ? null : systemByCode.get(systemCode);
        policy.put("systemName", system == null ? (systemCode == null ? "" : systemCode) : system.get("sysName"));
        String processKey = str(policy.get("processKey"));
        if (SCOPE_PROCESS.equals(str(policy.get("scopeType"))) || SCOPE_NODE.equals(str(policy.get("scopeType")))) {
            Map<String, Object> proc = processKey == null ? null : processByKey.get(processKey);
            if (proc != null) {
                policy.put("processName", proc.get("processName"));
                if (system == null) {
                    policy.put("systemName", proc.get("systemName"));
                }
            }
        }
        if (SCOPE_NODE.equals(str(policy.get("scopeType")))) {
            String nodeId = str(policy.get("nodeId"));
            if (nodeId != null && processKey != null && repositoryService != null) {
                List<Map<String, Object>> nodes = listProcessNodes(processKey);
                for (Map<String, Object> node : nodes) {
                    if (nodeId.equals(str(node.get("nodeId")))) {
                        policy.put("nodeName", node.get("nodeName"));
                        break;
                    }
                }
            }
        }
    }

    private Map<String, Map<String, Object>> loadSystemsByCode() {
        Map<String, Map<String, Object>> map = new LinkedHashMap<String, Map<String, Object>>();
        try {
            for (Map<String, Object> row : jdbcTemplate.queryForList(
                    "select id, sysname, syscode from act_system order by id asc")) {
                String code = valueIgnoreCase(row, "syscode");
                if (code == null) {
                    continue;
                }
                Map<String, Object> item = new LinkedHashMap<String, Object>();
                item.put("id", row.get("id"));
                item.put("sysName", valueIgnoreCase(row, "sysname"));
                item.put("sysCode", code);
                map.put(code, item);
            }
        } catch (Exception ignored) {
            // 系统表异常时仍允许展示策略，仅缺少名称。
        }
        return map;
    }

    private Map<String, Map<String, Object>> loadProcessesByKey() {
        Map<String, Map<String, Object>> map = new LinkedHashMap<String, Map<String, Object>>();
        try {
            String sql = "select p.KEY_ as PROCESS_KEY, p.NAME_ as PROCESS_NAME, p.VERSION_ as VERSION, "
                    + "md.systemid as SYSTEM_ID, c.syscode as SYSTEM_CODE, c.sysname as SYSTEM_NAME "
                    + "from ACT_RE_PROCDEF p "
                    + "left join ACT_RE_MODEL m on m.DEPLOYMENT_ID_ = p.DEPLOYMENT_ID_ "
                    + "left join model_detail md on md.modelid = m.ID_ "
                    + "left join act_system c on c.id = md.systemid "
                    + "order by p.KEY_ asc, p.VERSION_ desc";
            for (Map<String, Object> row : jdbcTemplate.queryForList(sql)) {
                String key = valueIgnoreCase(row, "PROCESS_KEY");
                if (key == null || map.containsKey(key)) {
                    continue;
                }
                Map<String, Object> item = new LinkedHashMap<String, Object>();
                item.put("processKey", key);
                item.put("processName", defaultIfBlank(valueIgnoreCase(row, "PROCESS_NAME"), key));
                item.put("systemCode", valueIgnoreCase(row, "SYSTEM_CODE"));
                item.put("systemName", valueIgnoreCase(row, "SYSTEM_NAME"));
                map.put(key, item);
            }
        } catch (Exception ignored) {
            // 流程表异常不影响基础展示。
        }
        return map;
    }

    private void upsert(String scopeType, String scopeKey, String key, String value, String valueType, String operator) {
        Map<String, Object> item = new LinkedHashMap<String, Object>();
        item.put("scopeType", scopeType);
        item.put("scopeKey", scopeKey);
        item.put("configKey", key);
        item.put("value", value == null ? "" : value);
        item.put("valueType", valueType == null ? "STRING" : valueType);
        item.put("secret", false);
        item.put("enabled", true);
        item.put("description", "Q-22 超时配置");
        configCenter.upsert(item, operator);
    }

    private void deleteKey(String scopeType, String scopeKey, String configKey, String operator) {
        List<Map<String, Object>> items = configCenter.listItems(scopeType, scopeKey, configKey);
        for (Map<String, Object> item : items) {
            if (!configKey.equals(str(item.get("config_key")))) {
                continue;
            }
            String id = trimToNull(str(item.get("id")));
            if (id != null) {
                configCenter.delete(id, operator);
            }
        }
    }

    private static List<String> fieldKeysForScope(String scopeType) {
        List<String> keys = new ArrayList<String>(Arrays.asList(
                KEY_DUE_HOURS, KEY_REMIND_ENABLED, KEY_REMIND_MAX_COUNT, KEY_REMIND_INTERVAL,
                KEY_ESCALATE_ENABLED, KEY_ESCALATE_TYPE, KEY_ESCALATE_TARGET, KEY_ESCALATE_LEVEL));
        if (SCOPE_NODE.equals(scopeType)) {
            keys.add(KEY_AUTO_PASS_ENABLED);
        }
        return keys;
    }

    private static boolean shouldDeleteAbsent(Map<String, Object> body, String key) {
        if (KEY_DUE_HOURS.equals(key)) {
            return body.containsKey("dueHours");
        }
        if (KEY_REMIND_ENABLED.equals(key)) {
            return body.containsKey("remindEnabled");
        }
        if (KEY_REMIND_MAX_COUNT.equals(key)) {
            return body.containsKey("remindMaxCount");
        }
        if (KEY_REMIND_INTERVAL.equals(key)) {
            return body.containsKey("remindIntervalMinutes");
        }
        if (KEY_ESCALATE_ENABLED.equals(key)) {
            return body.containsKey("escalateEnabled");
        }
        if (KEY_ESCALATE_TYPE.equals(key) || KEY_ESCALATE_TARGET.equals(key) || KEY_ESCALATE_LEVEL.equals(key)) {
            return body.containsKey("escalateType") || body.containsKey("escalateTarget") || body.containsKey("escalateLevel");
        }
        if (KEY_AUTO_PASS_ENABLED.equals(key)) {
            return body.containsKey("autoSkipEnabled") || body.containsKey("autoPassEnabled");
        }
        return false;
    }

    private static void putBooleanIfPresent(Map<String, Object> body, String field, String key,
                                            Map<String, String> values, Map<String, String> types) {
        if (!body.containsKey(field)) {
            return;
        }
        Object raw = body.get(field);
        if (raw == null || trimToNull(String.valueOf(raw)) == null) {
            return;
        }
        values.put(key, String.valueOf(isTrue(raw)));
        types.put(key, "BOOLEAN");
    }

    private static String nodeScopeKey(String processKey, String nodeId) {
        String proc = trimToNull(processKey);
        String node = trimToNull(nodeId);
        if (proc == null || node == null) {
            return null;
        }
        return proc + ":" + node;
    }

    private static int scopeOrder(String scopeType) {
        if (SCOPE_NODE.equals(scopeType)) return 0;
        if (SCOPE_PROCESS.equals(scopeType)) return 1;
        if (SCOPE_SYSTEM.equals(scopeType)) return 2;
        return 3;
    }

    private static int compareDateText(String a, String b) {
        return String.valueOf(a).compareTo(String.valueOf(b));
    }

    private static String valueIgnoreCase(Map<String, Object> row, String key) {
        if (row == null || key == null) {
            return null;
        }
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(key)) {
                return entry.getValue() == null ? null : String.valueOf(entry.getValue());
            }
        }
        return null;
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

    private static int parseIntStrict(String raw, String label) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(label + "必须为整数");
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

    private static String upper(String value) {
        return value == null ? null : value.trim().toUpperCase();
    }

    private static String defaultIfBlank(String value, String defaultValue) {
        return value == null || value.trim().isEmpty() ? defaultValue : value.trim();
    }

    private static String strOr(Object value, String defaultValue) {
        String s = str(value);
        return s == null || s.trim().isEmpty() ? defaultValue : s.trim();
    }

    private static String strOrEmpty(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String t = value.trim();
        return t.isEmpty() ? null : t;
    }
}