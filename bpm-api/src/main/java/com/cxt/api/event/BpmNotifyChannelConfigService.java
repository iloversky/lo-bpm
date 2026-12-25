package com.cxt.api.event;

import com.cxt.api.config.BpmConfigCenterService;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 消息通知渠道全局配置服务（邮件 SMTP / 钉钉机器人）。
 *
 * <p>渠道账号属于全局资源，固定写入配置中心 GLOBAL 作用域，不提供 SYSTEM / PROCESS / NODE 覆盖。
 * 密码、加签密钥等敏感项复用配置中心 AES-GCM 加密与脱敏能力。</p>
 */
@Service
public class BpmNotifyChannelConfigService {

    public static final String KEY_EMAIL_HOST = "notify.channel.email.host";
    public static final String KEY_EMAIL_PORT = "notify.channel.email.port";
    public static final String KEY_EMAIL_USERNAME = "notify.channel.email.username";
    public static final String KEY_EMAIL_PASSWORD = "notify.channel.email.password";
    public static final String KEY_EMAIL_FROM = "notify.channel.email.from";
    public static final String KEY_EMAIL_SSL = "notify.channel.email.sslEnabled";
    public static final String KEY_EMAIL_STARTTLS = "notify.channel.email.starttlsEnabled";
    public static final String KEY_DINGTALK_WEBHOOK = "notify.channel.dingtalk.webhook";
    public static final String KEY_DINGTALK_SECRET = "notify.channel.dingtalk.secret";

    private static final String MASK = "******";
    private static final String SCOPE_GLOBAL = "GLOBAL";
    private static final String SCOPE_KEY = "GLOBAL";
    private static final String OWNER = "消息通知 → 通知渠道配置";

    private final BpmConfigCenterService configCenter;

    public BpmNotifyChannelConfigService(BpmConfigCenterService configCenter) {
        this.configCenter = configCenter;
    }

    /** 管理端展示用配置：固定 GLOBAL，敏感项只返回是否已配置。 */
    public Map<String, Object> getSettings() {
        String emailHost = get(KEY_EMAIL_HOST);
        String emailPort = get(KEY_EMAIL_PORT);
        String emailUsername = get(KEY_EMAIL_USERNAME);
        String emailPassword = get(KEY_EMAIL_PASSWORD);
        String emailFrom = get(KEY_EMAIL_FROM);
        String emailSsl = get(KEY_EMAIL_SSL);
        String emailStarttls = get(KEY_EMAIL_STARTTLS);
        String dingtalkWebhook = get(KEY_DINGTALK_WEBHOOK);
        String dingtalkSecret = get(KEY_DINGTALK_SECRET);

        Map<String, Object> email = new LinkedHashMap<String, Object>();
        email.put("host", emailHost);
        email.put("port", parseIntOrDefault(emailPort, 587));
        email.put("username", emailUsername);
        email.put("passwordConfigured", notBlank(emailPassword));
        email.put("from", emailFrom);
        email.put("sslEnabled", "true".equalsIgnoreCase(emailSsl));
        email.put("starttlsEnabled", emailStarttls.isEmpty() || "true".equalsIgnoreCase(emailStarttls));
        email.put("configured", notBlank(emailHost) && notBlank(emailFrom));

        Map<String, Object> dingtalk = new LinkedHashMap<String, Object>();
        dingtalk.put("webhook", dingtalkWebhook);
        dingtalk.put("secretConfigured", notBlank(dingtalkSecret));
        dingtalk.put("configured", notBlank(dingtalkWebhook));

        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("scopeType", SCOPE_GLOBAL);
        result.put("scopeKey", SCOPE_KEY);
        result.put("email", email);
        result.put("dingtalk", dingtalk);
        return result;
    }

    /** 保存全局渠道配置；未填写的分段保持原值。 */
    public Map<String, Object> saveSettings(Map<String, Object> body, String operator) {
        if (body == null) {
            throw new IllegalArgumentException("通知渠道配置请求不能为空");
        }
        boolean changed = false;
        Map<String, Object> email = asMap(body.get("email"));
        if (email != null && hasEmailInput(email)) {
            saveEmail(email, operator);
            changed = true;
        }
        Map<String, Object> dingtalk = asMap(body.get("dingtalk"));
        if (dingtalk != null && hasDingTalkInput(dingtalk)) {
            saveDingTalk(dingtalk, operator);
            changed = true;
        }
        if (!changed) {
            throw new IllegalArgumentException("请至少填写一个通知渠道配置");
        }
        return getSettings();
    }

    /** 邮件通道运行时读取；未在配置中心配置时 configured=false，由通道回退 spring.mail.*。 */
    public EmailConfig getEmailConfig() {
        EmailConfig cfg = new EmailConfig();
        cfg.host = get(KEY_EMAIL_HOST);
        cfg.port = parseIntOrDefault(get(KEY_EMAIL_PORT), 587);
        cfg.username = get(KEY_EMAIL_USERNAME);
        cfg.password = get(KEY_EMAIL_PASSWORD);
        cfg.from = get(KEY_EMAIL_FROM);
        cfg.sslEnabled = "true".equalsIgnoreCase(get(KEY_EMAIL_SSL));
        String starttls = get(KEY_EMAIL_STARTTLS);
        cfg.starttlsEnabled = starttls.isEmpty() || "true".equalsIgnoreCase(starttls);
        cfg.configured = notBlank(cfg.host) && notBlank(cfg.from);
        return cfg;
    }

    /** 钉钉通道运行时读取；未配置时 webhook 为空，由通道回退 bpm.notify.dingtalk.webhook。 */
    public DingTalkConfig getDingTalkConfig() {
        DingTalkConfig cfg = new DingTalkConfig();
        cfg.webhook = get(KEY_DINGTALK_WEBHOOK);
        cfg.secret = get(KEY_DINGTALK_SECRET);
        cfg.configured = notBlank(cfg.webhook);
        return cfg;
    }

    private void saveEmail(Map<String, Object> email, String operator) {
        String host = str(email.get("host"));
        int port = parseIntOrDefault(str(email.get("port")), 587);
        String username = str(email.get("username"));
        String password = str(email.get("password"));
        String from = str(email.get("from"));
        boolean sslEnabled = bool(email.get("sslEnabled"), false);
        boolean starttlsEnabled = email.containsKey("starttlsEnabled")
                ? bool(email.get("starttlsEnabled"), !sslEnabled) : !sslEnabled;

        if (!notBlank(host)) {
            throw new IllegalArgumentException("邮件 SMTP 主机不能为空");
        }
        if (host.contains("://") || host.contains("/")) {
            throw new IllegalArgumentException("邮件 SMTP 主机只填写主机名，例如 smtp.example.com");
        }
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("邮件 SMTP 端口取值范围 1~65535");
        }
        if (!notBlank(from) || !from.contains("@")) {
            throw new IllegalArgumentException("发件人邮箱格式不正确");
        }
        if (sslEnabled && starttlsEnabled) {
            throw new IllegalArgumentException("SSL 与 STARTTLS 只能启用其中一个");
        }

        upsert(KEY_EMAIL_HOST, host, "STRING", false, "通知渠道配置：邮件 SMTP 主机", operator);
        upsert(KEY_EMAIL_PORT, String.valueOf(port), "NUMBER", false, "通知渠道配置：邮件 SMTP 端口", operator);
        upsert(KEY_EMAIL_USERNAME, username, "STRING", false, "通知渠道配置：邮件 SMTP 用户名", operator);
        if (notBlank(password) && !MASK.equals(password)) {
            upsert(KEY_EMAIL_PASSWORD, password, "SECRET", true, "通知渠道配置：邮件 SMTP 密码（密文）", operator);
        }
        upsert(KEY_EMAIL_FROM, from, "STRING", false, "通知渠道配置：邮件发件人", operator);
        upsert(KEY_EMAIL_SSL, String.valueOf(sslEnabled), "BOOLEAN", false, "通知渠道配置：邮件 SSL", operator);
        upsert(KEY_EMAIL_STARTTLS, String.valueOf(starttlsEnabled), "BOOLEAN", false,
                "通知渠道配置：邮件 STARTTLS", operator);
    }

    private void saveDingTalk(Map<String, Object> dingtalk, String operator) {
        String webhook = str(dingtalk.get("webhook"));
        String secret = str(dingtalk.get("secret"));
        if (!notBlank(webhook)) {
            throw new IllegalArgumentException("钉钉机器人 Webhook 不能为空");
        }
        if (!webhook.startsWith("http://") && !webhook.startsWith("https://")) {
            throw new IllegalArgumentException("钉钉机器人 Webhook 必须以 http:// 或 https:// 开头");
        }
        upsert(KEY_DINGTALK_WEBHOOK, webhook, "STRING", false, "通知渠道配置：钉钉机器人 Webhook", operator);
        if (notBlank(secret) && !MASK.equals(secret)) {
            upsert(KEY_DINGTALK_SECRET, secret, "SECRET", true, "通知渠道配置：钉钉机器人加签密钥（密文）", operator);
        }
    }

    private void upsert(String key, String value, String valueType, boolean secret, String description, String operator) {
        Map<String, Object> item = new LinkedHashMap<String, Object>();
        item.put("scopeType", SCOPE_GLOBAL);
        item.put("scopeKey", SCOPE_KEY);
        item.put("configKey", key);
        item.put("value", value == null ? "" : value);
        item.put("valueType", valueType);
        item.put("secret", secret);
        item.put("enabled", true);
        item.put("description", description);
        configCenter.upsert(item, operator);
    }

    private String get(String key) {
        String value = configCenter.getValue(key, null, null, null, "");
        return value == null ? "" : value.trim();
    }

    private static boolean hasEmailInput(Map<String, Object> email) {
        return notBlank(str(email.get("host")))
                || notBlank(str(email.get("username")))
                || notBlank(str(email.get("from")))
                || notBlank(usableSecret(email.get("password")));
    }

    private static boolean hasDingTalkInput(Map<String, Object> dingtalk) {
        return notBlank(str(dingtalk.get("webhook"))) || notBlank(usableSecret(dingtalk.get("secret")));
    }

    private static String usableSecret(Object value) {
        String secret = str(value);
        return MASK.equals(secret) ? null : secret;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return value instanceof Map ? (Map<String, Object>) value : null;
    }

    private static String str(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private static boolean notBlank(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private static int parseIntOrDefault(String value, int defaultValue) {
        if (!notBlank(value)) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private static boolean bool(Object value, boolean defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        String text = String.valueOf(value).trim();
        if (text.isEmpty()) {
            return defaultValue;
        }
        return "true".equalsIgnoreCase(text) || "1".equals(text) || "yes".equalsIgnoreCase(text);
    }

    public static class EmailConfig {
        public String host;
        public int port;
        public String username;
        public String password;
        public String from;
        public boolean sslEnabled;
        public boolean starttlsEnabled;
        public boolean configured;
    }

    public static class DingTalkConfig {
        public String webhook;
        public String secret;
        public boolean configured;
    }
}