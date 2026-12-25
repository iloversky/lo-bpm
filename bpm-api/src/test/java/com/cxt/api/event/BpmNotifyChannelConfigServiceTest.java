package com.cxt.api.event;

import com.cxt.api.config.BpmConfigCenterService;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class BpmNotifyChannelConfigServiceTest {

    private BpmConfigCenterService configCenter;
    private BpmNotifyChannelConfigService service;
    private Map<String, String> values;

    @Before
    public void setUp() {
        configCenter = mock(BpmConfigCenterService.class);
        values = new HashMap<String, String>();
        when(configCenter.getValue(anyString(), any(), any(), any(), anyString())).thenAnswer(invocation -> {
            String key = invocation.getArgument(0);
            String value = values.get(key);
            return value == null ? invocation.getArgument(4) : value;
        });
        service = new BpmNotifyChannelConfigService(configCenter);
    }

    @Test
    public void getSettingsMasksSecretsAndReportsConfiguredFlags() {
        values.put(BpmNotifyChannelConfigService.KEY_EMAIL_HOST, "smtp.example.com");
        values.put(BpmNotifyChannelConfigService.KEY_EMAIL_PORT, "465");
        values.put(BpmNotifyChannelConfigService.KEY_EMAIL_USERNAME, "bpm@example.com");
        values.put(BpmNotifyChannelConfigService.KEY_EMAIL_PASSWORD, "mail-pass");
        values.put(BpmNotifyChannelConfigService.KEY_EMAIL_FROM, "bpm@example.com");
        values.put(BpmNotifyChannelConfigService.KEY_EMAIL_SSL, "true");
        values.put(BpmNotifyChannelConfigService.KEY_EMAIL_STARTTLS, "false");
        values.put(BpmNotifyChannelConfigService.KEY_DINGTALK_WEBHOOK, "https://oapi.dingtalk.com/robot/send?access_token=x");
        values.put(BpmNotifyChannelConfigService.KEY_DINGTALK_SECRET, "SEC-test");

        Map<String, Object> settings = service.getSettings();
        assertEquals("GLOBAL", settings.get("scopeType"));
        Map<?, ?> email = (Map<?, ?>) settings.get("email");
        assertEquals("smtp.example.com", email.get("host"));
        assertEquals(465, email.get("port"));
        assertEquals(true, email.get("sslEnabled"));
        assertEquals(false, email.get("starttlsEnabled"));
        assertEquals(true, email.get("configured"));
        assertEquals(true, email.get("passwordConfigured"));
        assertFalse(email.containsKey("password"));
        Map<?, ?> dingtalk = (Map<?, ?>) settings.get("dingtalk");
        assertEquals(true, dingtalk.get("configured"));
        assertEquals(true, dingtalk.get("secretConfigured"));
        assertFalse(dingtalk.containsKey("secret"));
    }

    @Test
    public void saveSettingsWritesGlobalKeysAndPreservesMaskedPassword() {
        Map<String, Object> email = new LinkedHashMap<String, Object>();
        email.put("host", "smtp.example.com");
        email.put("port", "587");
        email.put("username", "bpm@example.com");
        email.put("password", "******");
        email.put("from", "bpm@example.com");
        email.put("sslEnabled", false);
        email.put("starttlsEnabled", true);
        Map<String, Object> dingtalk = new LinkedHashMap<String, Object>();
        dingtalk.put("webhook", "https://oapi.dingtalk.com/robot/send?access_token=x");
        dingtalk.put("secret", "SEC-new");
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("email", email);
        body.put("dingtalk", dingtalk);

        service.saveSettings(body, "ADMIN");

        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
        verify(configCenter, times(8)).upsert(captor.capture(), any());
        List<Map<String, Object>> items = captor.getAllValues();
        for (Map<String, Object> item : items) {
            assertEquals("GLOBAL", item.get("scopeType"));
            assertEquals("GLOBAL", item.get("scopeKey"));
        }
        assertTrue(items.stream().anyMatch(i -> BpmNotifyChannelConfigService.KEY_EMAIL_HOST.equals(i.get("configKey"))));
        assertTrue(items.stream().anyMatch(i -> BpmNotifyChannelConfigService.KEY_DINGTALK_SECRET.equals(i.get("configKey"))));
        assertTrue(items.stream().noneMatch(i -> BpmNotifyChannelConfigService.KEY_EMAIL_PASSWORD.equals(i.get("configKey"))));
    }

    @Test
    public void saveSettingsRejectsInvalidEmailCombination() {
        Map<String, Object> email = new LinkedHashMap<String, Object>();
        email.put("host", "smtp.example.com");
        email.put("port", "587");
        email.put("from", "bpm@example.com");
        email.put("sslEnabled", true);
        email.put("starttlsEnabled", true);
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("email", email);
        try {
            service.saveSettings(body, "ADMIN");
            fail("SSL and STARTTLS should not both be enabled");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("SSL 与 STARTTLS"));
        }
        verify(configCenter, never()).upsert(any(), any());
    }

    @Test
    public void saveSettingsRequiresAtLeastOneChannel() {
        try {
            service.saveSettings(new LinkedHashMap<String, Object>(), "ADMIN");
            fail("empty settings should be rejected");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("至少填写一个通知渠道"));
        }
    }
}