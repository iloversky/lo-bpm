package com.cxt.api.config;

import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class BpmConfigKeyRegistryTest {

    @Test
    public void genericKeyIsEditableAndNormalized() {
        assertTrue(BpmConfigKeyRegistry.isEditableInConfigCenter("auth.rateLimitPerMinute"));
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("scopeType", "system");
        body.put("scopeKey", "SALES");
        body.put("configKey", "auth.rateLimitPerMinute");
        body.put("value", " 120 ");
        Map<String, Object> normalized = BpmConfigKeyRegistry.normalizeEditableBody(body);
        assertEquals("SYSTEM", normalized.get("scopeType"));
        assertEquals("120", normalized.get("value"));
        assertEquals("NUMBER", normalized.get("valueType"));
        assertFalse((Boolean) normalized.get("secret"));
    }

    @Test
    public void unsupportedKeyIsRejected() {
        try {
            BpmConfigKeyRegistry.normalizeEditableBody(body("demo.timeout", "GLOBAL", "10"));
            fail("demo.timeout should be rejected");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("不支持的配置 Key"));
        }
    }

    @Test
    public void specializedKeyIsRejectedWithOwnerMenuHint() {
        try {
            BpmConfigKeyRegistry.normalizeEditableBody(body("notify.retry.max", "GLOBAL", "3"));
            fail("notify.retry.max should not be editable in generic config center");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("消息通知 → 通知策略"));
        }
        try {
            BpmConfigKeyRegistry.normalizeEditableBody(body("notify.channel.email.host", "GLOBAL", "smtp.example.com"));
            fail("notify.channel.email.host should not be editable in generic config center");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("消息通知 → 通知渠道配置"));
        }
        assertNotNull(BpmConfigKeyRegistry.requireSupported("notify.channel.dingtalk.webhook"));
        assertFalse(BpmConfigKeyRegistry.isEditableInConfigCenter("notify.channel.dingtalk.webhook"));
    }

    @Test
    public void scopeAndNumberValueAreValidated() {
        try {
            BpmConfigKeyRegistry.normalizeEditableBody(body("auth.rateLimitPerMinute", "PROCESS", "120"));
            fail("PROCESS scope should be rejected for auth.rateLimitPerMinute");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("仅支持作用域"));
        }
        try {
            BpmConfigKeyRegistry.normalizeEditableBody(body("auth.rateLimitPerMinute", "GLOBAL", "abc"));
            fail("non-number value should be rejected");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("必须为整数"));
        }
        assertNotNull(BpmConfigKeyRegistry.requireEditableInConfigCenter("auth.rateLimitPerMinute"));
    }

    private static Map<String, Object> body(String key, String scopeType, String value) {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("scopeType", scopeType);
        body.put("scopeKey", "GLOBAL".equals(scopeType) ? "GLOBAL" : "leave");
        body.put("configKey", key);
        body.put("value", value);
        return body;
    }
}