package com.cxt.api.config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 系统支持的配置 Key 注册表。
 *
 * <p>只有注册在这里的 Key 才允许写入配置中心；其中属于通知策略、超时策略、待办推送、待办代理等
 * 专项能力的 Key，由各自专项菜单维护，不允许在通用“参数配置”页面新增或修改。</p>
 */
public final class BpmConfigKeyRegistry {

    private BpmConfigKeyRegistry() {
    }

    public static final class KeyDef {
        public final String configKey;
        public final String label;
        public final String description;
        public final String valueType;
        public final List<String> scopeTypes;
        public final String ownerMenu;
        public final boolean editableInConfigCenter;
        public final String defaultValue;

        private KeyDef(String configKey, String label, String description, String valueType,
                       List<String> scopeTypes, String ownerMenu, boolean editableInConfigCenter,
                       String defaultValue) {
            this.configKey = configKey;
            this.label = label;
            this.description = description;
            this.valueType = valueType;
            this.scopeTypes = Collections.unmodifiableList(scopeTypes);
            this.ownerMenu = ownerMenu;
            this.editableInConfigCenter = editableInConfigCenter;
            this.defaultValue = defaultValue;
        }

        public Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<String, Object>();
            map.put("configKey", configKey);
            map.put("label", label);
            map.put("description", description);
            map.put("valueType", valueType);
            map.put("scopeTypes", new ArrayList<String>(scopeTypes));
            map.put("ownerMenu", ownerMenu);
            map.put("editableInConfigCenter", editableInConfigCenter);
            map.put("defaultValue", defaultValue);
            return map;
        }
    }

    private static final String MENU_CONFIG = "参数配置";
    private static final String MENU_NOTIFY = "消息通知 → 通知策略";
    private static final String MENU_NOTIFY_CHANNEL = "消息通知 → 通知渠道配置";
    private static final String MENU_TIMEOUT = "超时配置";
    private static final String MENU_TODO = "待办推送";
    private static final String MENU_AGENT = "待办代理";

    private static final List<String> ALL_SCOPES = Arrays.asList("GLOBAL", "SYSTEM", "PROCESS", "NODE");
    private static final List<String> GLOBAL_SYSTEM_SCOPES = Arrays.asList("GLOBAL", "SYSTEM");
    private static final List<String> NOTIFY_POLICY_SCOPES = Arrays.asList("GLOBAL", "SYSTEM", "PROCESS");

    private static final Map<String, KeyDef> KEYS = new LinkedHashMap<String, KeyDef>();

    static {
        // 通用参数：没有专项菜单，允许在“参数配置”页面维护
        register("auth.rateLimitPerMinute", "业务系统 API 限流（每分钟请求数）",
                "限制单个业务系统每分钟调用接口次数；默认 600，<=0 表示不限流。",
                "NUMBER", GLOBAL_SYSTEM_SCOPES, MENU_CONFIG, true, "600");

        // 消息通知 → 通知渠道配置（全局账号，不允许按作用域覆盖）
        List<String> globalOnly = Arrays.asList("GLOBAL");
        register("notify.channel.email.host", "邮件 SMTP 主机",
                "全局邮件通知使用的 SMTP 服务器主机名。",
                "STRING", globalOnly, MENU_NOTIFY_CHANNEL, false, "");
        register("notify.channel.email.port", "邮件 SMTP 端口",
                "全局邮件通知使用的 SMTP 端口，如 587 或 465。",
                "NUMBER", globalOnly, MENU_NOTIFY_CHANNEL, false, "587");
        register("notify.channel.email.username", "邮件 SMTP 用户名",
                "SMTP 登录用户名，可为空。",
                "STRING", globalOnly, MENU_NOTIFY_CHANNEL, false, "");
        register("notify.channel.email.password", "邮件 SMTP 密码",
                "SMTP 登录密码或授权码，敏感值加密存储。",
                "SECRET", globalOnly, MENU_NOTIFY_CHANNEL, false, "");
        register("notify.channel.email.from", "邮件发件人",
                "通知邮件的 From 地址。",
                "STRING", globalOnly, MENU_NOTIFY_CHANNEL, false, "");
        register("notify.channel.email.sslEnabled", "邮件 SSL",
                "是否启用 SMTP over SSL（通常用于 465 端口）。",
                "BOOLEAN", globalOnly, MENU_NOTIFY_CHANNEL, false, "false");
        register("notify.channel.email.starttlsEnabled", "邮件 STARTTLS",
                "是否启用 SMTP STARTTLS（通常用于 587 端口）。",
                "BOOLEAN", globalOnly, MENU_NOTIFY_CHANNEL, false, "true");
        register("notify.channel.dingtalk.webhook", "钉钉机器人 Webhook",
                "全局钉钉群机器人 Webhook 地址。",
                "STRING", globalOnly, MENU_NOTIFY_CHANNEL, false, "");
        register("notify.channel.dingtalk.secret", "钉钉机器人加签密钥",
                "钉钉群机器人安全设置的加签密钥，敏感值加密存储。",
                "SECRET", globalOnly, MENU_NOTIFY_CHANNEL, false, "");

        // 消息通知 → 通知策略（统一作用于待办与超时通知，不支持节点作用域）
        register("notify.todo.channels", "通知渠道（待办+超时）",
                "统一通知策略的通知渠道，JSON 数组，例如 [\"EMAIL\",\"DINGTALK\"]；待办与超时通知共用。",
                "JSON", NOTIFY_POLICY_SCOPES, MENU_NOTIFY, false, "[\"EMAIL\",\"DINGTALK\"]");
        register("notify.todo.processUrl", "通知流程链接模板（待办+超时）",
                "通知中的流程跳转地址模板，支持 ${taskId} 等变量；待办与超时通知共用。",
                "STRING", NOTIFY_POLICY_SCOPES, MENU_NOTIFY, false, "/task/todo?taskId=${taskId}");
        register("notify.retry.max", "通知最大重试次数",
                "通知发送失败后的最大重试次数；待办与超时通知共用。",
                "NUMBER", NOTIFY_POLICY_SCOPES, MENU_NOTIFY, false, "3");
        register("notify.retry.intervalSeconds", "通知重试间隔（秒）",
                "通知失败重试间隔秒数；待办与超时通知共用。",
                "NUMBER", NOTIFY_POLICY_SCOPES, MENU_NOTIFY, false, "60");

        // 超时配置（统一在“系统设置 → 超时配置”维护）
        register("timeout.policy.dueHours", "超时到期工时",
                "任务到期所需工作小时数，按工作日历计算。",
                "NUMBER", ALL_SCOPES, MENU_TIMEOUT, false, "");
        register("timeout.policy.remindEnabled", "开启超时提醒",
                "是否在任务到期后发送超时提醒。",
                "BOOLEAN", ALL_SCOPES, MENU_TIMEOUT, false, "false");
        register("timeout.policy.remindMaxCount", "超时提醒最大次数",
                "单个任务最多发送超时提醒的次数。",
                "NUMBER", ALL_SCOPES, MENU_TIMEOUT, false, "0");
        register("timeout.policy.remindIntervalMinutes", "超时提醒间隔（分钟）",
                "两次超时提醒之间的间隔分钟数。",
                "NUMBER", ALL_SCOPES, MENU_TIMEOUT, false, "60");
        register("timeout.policy.escalateEnabled", "开启超时升级",
                "任务超时后是否升级通知。",
                "BOOLEAN", ALL_SCOPES, MENU_TIMEOUT, false, "false");
        register("timeout.policy.escalateType", "升级对象类型",
                "超时升级对象类型：leader 当前处理人部门领导、user 指定人员、role 指定角色。",
                "STRING", ALL_SCOPES, MENU_TIMEOUT, false, "leader");
        register("timeout.policy.escalateTarget", "升级对象目标",
                "指定人员 ID 或角色编码；leader 类型无需填写。",
                "STRING", ALL_SCOPES, MENU_TIMEOUT, false, "");
        register("timeout.policy.escalateLevel", "升级向上层级",
                "当前处理人部门领导向上查找层级，默认 1。",
                "NUMBER", ALL_SCOPES, MENU_TIMEOUT, false, "1");
        register("timeout.policy.escalationExpression", "超时升级表达式（兼容）",
                "兼容旧版本的手写升级表达式；新配置请使用结构化升级对象。",
                "STRING", ALL_SCOPES, MENU_TIMEOUT, false, "");
        register("timeout.policy.autoPassEnabled", "开启到期自动跳过",
                "任务超时后是否自动跳过当前节点；仅节点策略支持配置。",
                "BOOLEAN", Arrays.asList("NODE"), MENU_TIMEOUT, false, "false");
        register("timeout.holiday.source", "节假日来源",
                "工作日历节假日来源：MANUAL 手工维护或 API 接口同步。",
                "STRING", GLOBAL_SYSTEM_SCOPES, MENU_TIMEOUT, false, "MANUAL");
        register("timeout.holiday.apiUrl", "节假日同步接口地址",
                "节假日接口同步方式下使用的外部接口地址。",
                "STRING", GLOBAL_SYSTEM_SCOPES, MENU_TIMEOUT, false, "");

        // 待办推送
        register("todo.unified.enabled", "开启统一待办推送",
                "待办创建、完成时是否推送到业务系统。",
                "BOOLEAN", GLOBAL_SYSTEM_SCOPES, MENU_TODO, false, "false");
        register("todo.unified.pushUrl", "待办推送地址",
                "业务系统接收待办推送的接口地址。",
                "STRING", GLOBAL_SYSTEM_SCOPES, MENU_TODO, false, "");
        register("todo.unified.completeUrl", "待办完成回调地址",
                "业务系统完成待办后回调平台的接口地址。",
                "STRING", GLOBAL_SYSTEM_SCOPES, MENU_TODO, false, "");
        register("todo.unified.authType", "待办推送认证方式",
                "调用业务系统待办接口的认证方式，如 NONE、BEARER。",
                "STRING", GLOBAL_SYSTEM_SCOPES, MENU_TODO, false, "NONE");
        register("todo.unified.authToken", "待办推送认证令牌",
                "调用业务系统待办接口的认证令牌，敏感值加密存储。",
                "SECRET", GLOBAL_SYSTEM_SCOPES, MENU_TODO, false, "");
        register("todo.unified.timeoutMs", "待办推送超时（毫秒）",
                "调用业务系统待办接口的连接/读取超时毫秒数。",
                "NUMBER", GLOBAL_SYSTEM_SCOPES, MENU_TODO, false, "3000");
        register("todo.unified.maxRetry", "待办推送最大重试次数",
                "待办推送失败后的最大重试次数。",
                "NUMBER", GLOBAL_SYSTEM_SCOPES, MENU_TODO, false, "5");

        // 待办代理
        register("agent.external.enabled", "开启外部待办代理",
                "是否调用外部代理服务解析代理人。",
                "BOOLEAN", Arrays.asList("GLOBAL", "SYSTEM", "PROCESS"), MENU_AGENT, false, "false");
        register("agent.external.endpoint", "外部代理服务地址",
                "外部待办代理服务接口地址。",
                "STRING", Arrays.asList("GLOBAL", "SYSTEM", "PROCESS"), MENU_AGENT, false, "");
        register("agent.external.authType", "外部代理认证方式",
                "调用外部代理服务的认证方式，如 NONE、BEARER。",
                "STRING", Arrays.asList("GLOBAL", "SYSTEM", "PROCESS"), MENU_AGENT, false, "NONE");
        register("agent.external.authToken", "外部代理认证令牌",
                "调用外部代理服务的认证令牌，敏感值加密存储。",
                "SECRET", Arrays.asList("GLOBAL", "SYSTEM", "PROCESS"), MENU_AGENT, false, "");
        register("agent.external.timeoutMs", "外部代理超时（毫秒）",
                "调用外部代理服务的超时毫秒数。",
                "NUMBER", Arrays.asList("GLOBAL", "SYSTEM", "PROCESS"), MENU_AGENT, false, "3000");
        register("agent.external.cacheTtlSeconds", "外部代理缓存时间（秒）",
                "外部代理解析结果的本地缓存有效秒数。",
                "NUMBER", Arrays.asList("GLOBAL", "SYSTEM", "PROCESS"), MENU_AGENT, false, "60");
        register("agent.external.fallback", "外部代理降级策略",
                "外部代理不可用时的处理策略，如 KEEP_ASSIGNEE。",
                "STRING", Arrays.asList("GLOBAL", "SYSTEM", "PROCESS"), MENU_AGENT, false, "KEEP_ASSIGNEE");
    }

    private static void register(String configKey, String label, String description, String valueType,
                                 List<String> scopeTypes, String ownerMenu, boolean editableInConfigCenter,
                                 String defaultValue) {
        KEYS.put(configKey, new KeyDef(configKey, label, description, valueType, scopeTypes,
                ownerMenu, editableInConfigCenter, defaultValue));
    }

    public static List<Map<String, Object>> describeAll() {
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        for (KeyDef def : KEYS.values()) {
            result.add(def.toMap());
        }
        return result;
    }

    public static KeyDef find(String configKey) {
        if (configKey == null) {
            return null;
        }
        return KEYS.get(configKey.trim());
    }

    public static boolean isSupported(String configKey) {
        return find(configKey) != null;
    }

    public static boolean isEditableInConfigCenter(String configKey) {
        KeyDef def = find(configKey);
        return def != null && def.editableInConfigCenter;
    }

    public static KeyDef requireSupported(String configKey) {
        KeyDef def = find(configKey);
        if (def == null) {
            throw new IllegalArgumentException("不支持的配置 Key：" + configKey
                    + "。请使用系统支持的配置项；专项配置请前往对应功能菜单维护。");
        }
        return def;
    }

    public static KeyDef requireEditableInConfigCenter(String configKey) {
        KeyDef def = requireSupported(configKey);
        if (!def.editableInConfigCenter) {
            throw new IllegalArgumentException("配置 Key「" + def.configKey + "」属于专项配置，请在「"
                    + def.ownerMenu + "」中维护，不能在此新增或修改。");
        }
        return def;
    }

    /**
     * 校验并规范化“参数配置”页面提交的内容：仅允许通用 Key，并校验收敛其作用域、值类型及取值格式。
     */
    public static Map<String, Object> normalizeEditableBody(Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("配置请求不能为空");
        }
        String rawKey = body.get("configKey") == null ? null : String.valueOf(body.get("configKey")).trim();
        if (rawKey == null || rawKey.isEmpty()) {
            throw new IllegalArgumentException("configKey 不能为空");
        }
        KeyDef def = requireEditableInConfigCenter(rawKey);

        String scopeType = body.get("scopeType") == null ? "GLOBAL" : String.valueOf(body.get("scopeType")).trim().toUpperCase();
        if (!def.scopeTypes.contains(scopeType)) {
            throw new IllegalArgumentException("配置 Key「" + def.configKey + "」仅支持作用域："
                    + String.join(" / ", def.scopeTypes));
        }

        Object rawValue = body.get("value");
        if (rawValue == null) {
            rawValue = body.get("configValue");
        }
        if (rawValue == null || String.valueOf(rawValue).trim().isEmpty()) {
            throw new IllegalArgumentException("value 不能为空");
        }
        String value = String.valueOf(rawValue).trim();
        if ("NUMBER".equals(def.valueType)) {
            try {
                Integer.parseInt(value);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("配置 Key「" + def.configKey + "」的值必须为整数");
            }
        }

        Map<String, Object> normalized = new LinkedHashMap<String, Object>(body);
        normalized.put("configKey", def.configKey);
        normalized.put("scopeType", scopeType);
        normalized.put("value", value);
        normalized.put("valueType", def.valueType);
        normalized.put("secret", "SECRET".equals(def.valueType));
        return normalized;
    }
}