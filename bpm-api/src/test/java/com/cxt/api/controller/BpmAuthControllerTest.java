package com.cxt.api.controller;

import com.cxt.api.auth.BpmAuthException;
import com.cxt.api.auth.BpmAuthPrincipal;
import com.cxt.api.auth.BpmTenantContext;
import com.cxt.api.common.Result;
import com.cxt.api.dto.BpmTokenExchangeRequest;
import com.cxt.api.service.BpmAuthService;
import com.cxt.vo.BpmAuthTokenVo;
import com.cxt.vo.BpmAuthMeVo;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * B-01 认证 Controller 单测。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmAuthControllerTest {

    private StubAuthService authService;
    private BpmAuthController controller;

    @Before
    public void setUp() {
        authService = new StubAuthService();
        controller = new BpmAuthController(authService);
    }

    @After
    public void tearDown() {
        BpmTenantContext.clear();
    }

    @Test
    public void tokenShouldReturn200AndDataOnSuccess() {
        BpmAuthTokenVo vo = new BpmAuthTokenVo();
        vo.setTokenType("Bearer");
        vo.setAccessToken("bpm_at_token");
        vo.setSystemCode("SYS_A");
        authService.exchangeResult = vo;
        BpmTokenExchangeRequest req = new BpmTokenExchangeRequest();
        req.setAppKey("AK123");
        req.setAppSecret("secret");
        MockHttpServletRequest http = new MockHttpServletRequest("POST", "/api/v1/auth/token");
        http.addHeader("X-Forwarded-For", "10.1.1.1, 10.0.0.1");

        ResponseEntity<Result<?>> response = controller.token(req, http);

        Assert.assertEquals(200, response.getStatusCodeValue());
        Assert.assertTrue(response.getBody().isSuccess());
        Assert.assertSame(vo, response.getBody().getData());
        Assert.assertEquals("AK123", authService.lastExchange.getAppKey());
        Assert.assertEquals("10.1.1.1", authService.lastClientIp);
    }

    @Test
    public void tokenShouldAcceptAccountAlias() {
        BpmTokenExchangeRequest req = new BpmTokenExchangeRequest();
        req.setAccount("AK_ALIAS");
        req.setAppSecret("secret");

        ResponseEntity<Result<?>> response = controller.token(req, new MockHttpServletRequest());

        Assert.assertEquals(200, response.getStatusCodeValue());
        Assert.assertSame(req, authService.lastExchange);
    }

    @Test
    public void tokenShouldReturn400WhenCredentialsMissing() {
        BpmTokenExchangeRequest req = new BpmTokenExchangeRequest();
        req.setAppKey("AK123");
        ResponseEntity<Result<?>> response = controller.token(req, new MockHttpServletRequest());

        Assert.assertEquals(400, response.getStatusCodeValue());
        Assert.assertEquals(Integer.valueOf(1001), response.getBody().getCode());
        Assert.assertEquals("appKey 和 appSecret 不能为空", response.getBody().getMessage());

        ResponseEntity<Result<?>> nullBody = controller.token(null, new MockHttpServletRequest());
        Assert.assertEquals(400, nullBody.getStatusCodeValue());
        Assert.assertEquals(Integer.valueOf(1001), nullBody.getBody().getCode());
        Assert.assertEquals(0, authService.exchangeCalls);
    }

    @Test
    public void tokenShouldReturn401GenericMessageOnAuthFailure() {
        authService.exchangeError = new BpmAuthException("内部原因不泄漏");
        BpmTokenExchangeRequest req = new BpmTokenExchangeRequest();
        req.setAppKey("AK123");
        req.setAppSecret("bad");
        ResponseEntity<Result<?>> response = controller.token(req, new MockHttpServletRequest());

        Assert.assertEquals(401, response.getStatusCodeValue());
        Assert.assertEquals(Integer.valueOf(1003), response.getBody().getCode());
        Assert.assertEquals("未授权", response.getBody().getMessage());
        Assert.assertNull(response.getBody().getData());
    }

    @Test
    public void tokenShouldReturn500OnUnexpectedError() {
        authService.exchangeError = new RuntimeException("db down");
        BpmTokenExchangeRequest req = new BpmTokenExchangeRequest();
        req.setAppKey("AK123");
        req.setAppSecret("secret");
        ResponseEntity<Result<?>> response = controller.token(req, new MockHttpServletRequest());

        Assert.assertEquals(500, response.getStatusCodeValue());
        Assert.assertEquals(Integer.valueOf(2001), response.getBody().getCode());
        Assert.assertEquals("系统异常，请稍后重试", response.getBody().getMessage());
    }

    @Test
    public void meShouldReturn401WhenTenantContextMissing() {
        ResponseEntity<Result<?>> response = controller.me();
        Assert.assertEquals(401, response.getStatusCodeValue());
        Assert.assertEquals(Integer.valueOf(1003), response.getBody().getCode());
    }

    @Test
    public void meShouldReturnCurrentPrincipal() {
        BpmAuthPrincipal principal = new BpmAuthPrincipal();
        principal.setSystemCode("SYS_ME");
        principal.setTokenId("T_ME");
        principal.setTokenType("STATIC");
        principal.setAuthType("TOKEN");
        principal.setScopes(new java.util.LinkedHashSet<String>(java.util.Arrays.asList("a", "b")));
        principal.setExpiresAt(new Date(1700000000000L));
        BpmTenantContext.set(principal);

        ResponseEntity<Result<?>> response = controller.me();

        Assert.assertEquals(200, response.getStatusCodeValue());
        BpmAuthMeVo vo = (BpmAuthMeVo) response.getBody().getData();
        Assert.assertEquals("SYS_ME", vo.getSystemCode());
        Assert.assertEquals("T_ME", vo.getTokenId());
        Assert.assertEquals("STATIC", vo.getTokenType());
        Assert.assertEquals("TOKEN", vo.getAuthType());
        Assert.assertEquals(2, vo.getScopes().size());
        Assert.assertTrue(vo.getScopes().contains("a"));
        Assert.assertEquals(new Date(1700000000000L), vo.getExpiresAt());
    }

    private static class StubAuthService implements BpmAuthService {
        private BpmAuthTokenVo exchangeResult = new BpmAuthTokenVo();
        private RuntimeException exchangeError;
        private int exchangeCalls;
        private BpmTokenExchangeRequest lastExchange;
        private String lastClientIp;

        @Override
        public com.cxt.vo.BpmAuthTokenVo exchangeToken(BpmTokenExchangeRequest request, String clientIp) {
            exchangeCalls++;
            lastExchange = request;
            lastClientIp = clientIp;
            if (exchangeError != null) {
                throw exchangeError;
            }
            return exchangeResult;
        }

        @Override
        public com.cxt.vo.BpmSystemRegisteredVo registerSystem(com.cxt.api.dto.BpmSystemRegisterRequest request, String operator) {
            throw new UnsupportedOperationException();
        }

        @Override
        public java.util.List<com.cxt.vo.BpmSystemVo> listSystems() {
            throw new UnsupportedOperationException();
        }

        @Override
        public com.cxt.vo.BpmTokenIssuedVo issueToken(String systemCode, com.cxt.api.dto.BpmTokenIssueRequest request, String operator) {
            throw new UnsupportedOperationException();
        }

        @Override
        public com.cxt.vo.BpmTokenIssuedVo rotateToken(String tokenId, String operator) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean revokeToken(String tokenId, String operator) {
            throw new UnsupportedOperationException();
        }

        @Override
        public java.util.List<com.cxt.vo.BpmTokenVo> listTokens(String systemCode) {
            throw new UnsupportedOperationException();
        }

        @Override
        public BpmAuthPrincipal authenticate(String rawToken, String expectedSystemCode, String clientIp) {
            throw new UnsupportedOperationException();
        }
    }
}