package com.cxt.api.service.impl;

import com.cxt.api.dto.BpmIdentityConfigRequest;
import com.cxt.api.identity.BpmIdentityException;
import com.cxt.api.identity.BpmIdentityProperties;
import com.cxt.api.support.InMemoryBpmIdentityMapper;
import com.cxt.entity.BpmIdentityConfig;
import com.cxt.vo.BpmIdentityConfigVo;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * B-02 身份接口配置服务测试。
 */
public class BpmIdentityConfigServiceImplTest {

    private BpmIdentityConfigServiceImpl service;
    private InMemoryBpmIdentityMapper mapper;
    private BpmIdentityProperties properties;

    @Before
    public void setUp() {
        service = new BpmIdentityConfigServiceImpl();
        mapper = new InMemoryBpmIdentityMapper();
        properties = new BpmIdentityProperties();
        properties.setEnabled(false);
        properties.setSecretKey("unit-test-key");
        ReflectionTestUtils.setField(service, "mapper", mapper);
        ReflectionTestUtils.setField(service, "properties", properties);
        ReflectionTestUtils.setField(service, "secretKey", "unit-test-key");
    }

    private BpmIdentityConfigRequest request() {
        BpmIdentityConfigRequest req = new BpmIdentityConfigRequest();
        req.baseUrl = "http://identity.local/";
        req.authType = "bearer";
        req.authSecret = "raw-token";
        req.emptyPolicy = "auto_pass";
        req.enabled = Boolean.TRUE;
        req.fallbackAdmin = "ADMIN";
        return req;
    }

    @Test
    public void saveNewConfigEncryptsSecretAndReturnsMaskedVo() {
        BpmIdentityConfigVo vo = service.saveConfig("S1", request(), "ADMIN");
        Assert.assertEquals("S1", vo.getSystemCode());
        Assert.assertEquals("http://identity.local", vo.getBaseUrl());
        Assert.assertEquals("BEARER", vo.getAuthType());
        Assert.assertEquals("******", vo.getAuthSecretMasked());
        Assert.assertEquals("AUTO_PASS", vo.getEmptyPolicy());
        Assert.assertEquals(Integer.valueOf(1), vo.getVersion());

        BpmIdentityConfig stored = mapper.configs.get("S1");
        Assert.assertNotNull(stored);
        Assert.assertTrue(stored.getAuthSecret().startsWith("enc:v1:"));
        Assert.assertFalse(stored.getAuthSecret().contains("raw-token"));

        BpmIdentityConfig resolved = service.resolveConfig("S1");
        Assert.assertEquals("raw-token", resolved.getAuthSecret());
        Assert.assertEquals("http://identity.local", resolved.getBaseUrl());
        Assert.assertEquals(Integer.valueOf(3000), resolved.getConnectTimeoutMs());
        Assert.assertEquals(Integer.valueOf(5000), resolved.getReadTimeoutMs());
    }

    @Test
    public void updateConfigNeedsMatchingVersionAndKeepsSecretWhenBlank() {
        service.saveConfig("S1", request(), "ADMIN");
        BpmIdentityConfigRequest update = request();
        update.baseUrl = "http://identity2.local";
        update.authSecret = null;
        update.version = 1;
        BpmIdentityConfigVo vo = service.saveConfig("S1", update, "ADMIN2");
        Assert.assertEquals("http://identity2.local", vo.getBaseUrl());
        Assert.assertEquals(Integer.valueOf(2), vo.getVersion());
        Assert.assertEquals("raw-token", service.resolveConfig("S1").getAuthSecret());

        BpmIdentityConfigRequest stale = request();
        stale.version = 1;
        try {
            service.saveConfig("S1", stale, "ADMIN");
            Assert.fail("stale version should fail");
        } catch (BpmIdentityException e) {
            Assert.assertEquals(BpmIdentityException.CODE_CONFIG_ERROR, e.getCode());
        }
    }

    @Test
    public void updateConfigWithNewSecretReEncrypts() {
        service.saveConfig("S1", request(), "ADMIN");
        BpmIdentityConfigRequest update = request();
        update.authSecret = "new-token";
        update.version = 1;
        service.saveConfig("S1", update, "ADMIN");
        Assert.assertEquals("new-token", service.resolveConfig("S1").getAuthSecret());
    }

    @Test
    public void rejectsInvalidInput() {
        try {
            service.saveConfig("bad code", request(), "ADMIN");
            Assert.fail();
        } catch (BpmIdentityException e) {
            Assert.assertEquals(BpmIdentityException.CODE_CONFIG_ERROR, e.getCode());
        }
        BpmIdentityConfigRequest noUrl = request();
        noUrl.baseUrl = " ";
        try {
            service.saveConfig("S1", noUrl, "ADMIN");
            Assert.fail();
        } catch (BpmIdentityException e) {
            Assert.assertEquals(BpmIdentityException.CODE_CONFIG_ERROR, e.getCode());
        }
        BpmIdentityConfigRequest badAuth = request();
        badAuth.authType = "KERBEROS";
        try {
            service.saveConfig("S1", badAuth, "ADMIN");
            Assert.fail();
        } catch (BpmIdentityException e) {
            Assert.assertEquals(BpmIdentityException.CODE_CONFIG_ERROR, e.getCode());
        }
    }

    @Test
    public void disabledConfigIsRejectedAndMissingConfigFallsBackToProperties() {
        try {
            service.resolveConfig("S1");
            Assert.fail();
        } catch (BpmIdentityException e) {
            Assert.assertEquals(BpmIdentityException.CODE_DISABLED, e.getCode());
        }
        properties.setEnabled(true);
        properties.setBaseUrl("http://props.local");
        BpmIdentityConfig config = service.resolveConfig("S1");
        Assert.assertEquals("http://props.local", config.getBaseUrl());
        Assert.assertEquals("FAIL", config.getEmptyPolicy());
    }

    @Test
    public void maskedQueryReturnsNullWhenAbsent() {
        Assert.assertNull(service.getMaskedConfig("NONE"));
        service.saveConfig("S1", request(), "ADMIN");
        Assert.assertEquals("******", service.getMaskedConfig("S1").getAuthSecretMasked());
    }
}