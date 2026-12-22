package com.cxt.api.controller;

import com.cxt.api.auth.BpmAuthPrincipal;
import com.cxt.api.auth.BpmTenantContext;
import com.cxt.api.common.Result;
import com.cxt.api.identity.BpmParticipantResolver;
import com.cxt.api.identity.ParticipantResolveRequest;
import com.cxt.api.support.FakeBpmIdentityConfigService;
import com.cxt.api.support.FakeBpmIdentityProvider;
import com.cxt.api.support.RecordingIdentityLogService;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.springframework.http.ResponseEntity;

/**
 * B-02 对外解析控制器测试。
 */
public class BpmIdentityControllerTest {

    private BpmIdentityController controller;
    private FakeBpmIdentityProvider provider;
    private FakeBpmIdentityConfigService configService;

    @Before
    public void setUp() {
        provider = new FakeBpmIdentityProvider();
        configService = new FakeBpmIdentityConfigService();
        configService.simple("S1");
        BpmParticipantResolver resolver = new BpmParticipantResolver(provider, configService,
                new RecordingIdentityLogService());
        controller = new BpmIdentityController(resolver);
        BpmAuthPrincipal principal = new BpmAuthPrincipal();
        principal.setSystemCode("S1");
        BpmTenantContext.set(principal);
    }

    @After
    public void tearDown() {
        BpmTenantContext.clear();
    }

    @Test
    public void returnsResolvedUsers() {
        provider.addUser("u1");
        ResponseEntity<Result<?>> response = controller.resolve(new ParticipantResolveRequest("user:u1", "starter", null));
        Assert.assertEquals(200, response.getStatusCodeValue());
        Assert.assertEquals(Integer.valueOf(0), response.getBody().getCode());
        Assert.assertNotNull(response.getBody().getData());
    }

    @Test
    public void missingTenantReturns401() {
        BpmTenantContext.clear();
        ResponseEntity<Result<?>> response = controller.resolve(new ParticipantResolveRequest("user:u1", "s", null));
        Assert.assertEquals(401, response.getStatusCodeValue());
        Assert.assertEquals(Integer.valueOf(1003), response.getBody().getCode());
    }

    @Test
    public void invalidExpressionReturns400() {
        ResponseEntity<Result<?>> response = controller.resolve(new ParticipantResolveRequest("bad", "s", null));
        Assert.assertEquals(400, response.getStatusCodeValue());
        Assert.assertEquals(Integer.valueOf(2001), response.getBody().getCode());
    }

    @Test
    public void remoteFailureWithFailPolicyReturns503() {
        provider.failGetUser = true;
        ResponseEntity<Result<?>> response = controller.resolve(new ParticipantResolveRequest("user:u1", "s", null));
        Assert.assertEquals(503, response.getStatusCodeValue());
        Assert.assertTrue(response.getBody().getMessage().contains("FAIL"));
    }
}