package com.cxt.api.controller;

import com.cxt.api.common.Result;
import com.cxt.api.dto.BpmIdentityConfigRequest;
import com.cxt.api.identity.BpmIdentityProperties;
import com.cxt.api.identity.BpmParticipantResolver;
import com.cxt.api.service.impl.BpmIdentityConfigServiceImpl;
import com.cxt.api.support.FakeBpmIdentityConfigService;
import com.cxt.api.support.FakeBpmIdentityProvider;
import com.cxt.api.support.InMemoryBpmIdentityMapper;
import com.cxt.api.support.RecordingIdentityLogService;
import com.cxt.vo.BpmIdentityConfigVo;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * B-02 管理端配置接口测试。
 */
public class BpmIdentityAdminControllerTest {

    private BpmIdentityAdminController controller;
    private InMemoryBpmIdentityMapper mapper;

    @Before
    public void setUp() {
        mapper = new InMemoryBpmIdentityMapper();
        BpmIdentityConfigServiceImpl configService = new BpmIdentityConfigServiceImpl();
        BpmIdentityProperties properties = new BpmIdentityProperties();
        properties.setSecretKey("unit-test-key");
        ReflectionTestUtils.setField(configService, "mapper", mapper);
        ReflectionTestUtils.setField(configService, "properties", properties);
        ReflectionTestUtils.setField(configService, "secretKey", "unit-test-key");
        FakeBpmIdentityProvider provider = new FakeBpmIdentityProvider();
        FakeBpmIdentityConfigService fakeConfig = new FakeBpmIdentityConfigService();
        fakeConfig.simple("S1");
        BpmParticipantResolver resolver = new BpmParticipantResolver(provider, fakeConfig, new RecordingIdentityLogService());
        controller = new BpmIdentityAdminController(configService, resolver);
    }

    private MockHttpServletRequest request(String user) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        if (user != null) {
            MockHttpSession session = new MockHttpSession();
            session.setAttribute("loginUser", user);
            req.setSession(session);
        }
        return req;
    }

    private BpmIdentityConfigRequest configRequest() {
        BpmIdentityConfigRequest req = new BpmIdentityConfigRequest();
        req.baseUrl = "http://127.0.0.1:18099";
        req.authType = "NONE";
        req.enabled = Boolean.TRUE;
        return req;
    }

    @Test
    public void sessionAndAdminAreRequired() {
        ResponseEntity<Result<?>> noLogin = controller.getConfig("S1", request(null));
        Assert.assertEquals(401, noLogin.getStatusCodeValue());
        Assert.assertEquals(Integer.valueOf(1002), noLogin.getBody().getCode());

        ResponseEntity<Result<?>> forbidden = controller.getConfig("S1", request("LISI"));
        Assert.assertEquals(403, forbidden.getStatusCodeValue());
        Assert.assertEquals(Integer.valueOf(1004), forbidden.getBody().getCode());
    }

    @Test
    public void adminCanSaveQueryAndRefreshConfig() {
        ResponseEntity<Result<?>> saved = controller.saveConfig("S1", configRequest(), request("ADMIN"));
        Assert.assertEquals(200, saved.getStatusCodeValue());
        BpmIdentityConfigVo vo = (BpmIdentityConfigVo) saved.getBody().getData();
        Assert.assertEquals("S1", vo.getSystemCode());
        Assert.assertEquals(Integer.valueOf(1), vo.getVersion());

        ResponseEntity<Result<?>> got = controller.getConfig("S1", request("ADMIN"));
        Assert.assertEquals(200, got.getStatusCodeValue());
        Assert.assertNotNull(got.getBody().getData());

        ResponseEntity<Result<?>> refreshed = controller.refreshCache("S1", request("ADMIN"));
        Assert.assertEquals(200, refreshed.getStatusCodeValue());
        Assert.assertEquals(Boolean.TRUE, refreshed.getBody().getData());
    }

    @Test
    public void invalidConfigReturns400() {
        BpmIdentityConfigRequest req = configRequest();
        req.authType = "BAD";
        ResponseEntity<Result<?>> response = controller.saveConfig("S1", req, request("ADMIN"));
        Assert.assertEquals(400, response.getStatusCodeValue());
        Assert.assertEquals(Integer.valueOf(2001), response.getBody().getCode());
    }
}