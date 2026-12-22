package com.cxt.api.auth;

import com.cxt.api.dto.BpmSystemRegisterRequest;
import com.cxt.api.dto.BpmTokenExchangeRequest;
import com.cxt.api.dto.BpmTokenIssueRequest;
import com.cxt.api.service.BpmAuthService;
import com.cxt.api.support.RecordingBpmAuditService;
import com.cxt.vo.BpmAuthTokenVo;
import com.cxt.vo.BpmSystemRegisteredVo;
import com.cxt.vo.BpmSystemVo;
import com.cxt.vo.BpmTokenIssuedVo;
import com.cxt.vo.BpmTokenVo;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;

import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * B-01 鉴权拦截器单测：/api/v1/** 强制 Token，/restOperate/** 灰度三模式，租户上下文与审计。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmAuthInterceptorTest {

    private StubAuthService authService;
    private RecordingBpmAuditService audit;
    private ObjectMapper objectMapper;
    private BpmAuthInterceptor interceptor;

    @Before
    public void setUp() {
        authService = new StubAuthService();
        audit = new RecordingBpmAuditService();
        objectMapper = new ObjectMapper();
        interceptor = new BpmAuthInterceptor(authService, audit, new BpmAuthProperties("shadow"), objectMapper);
    }

    @After
    public void tearDown() {
        BpmTenantContext.clear();
    }

    @Test
    public void apiV1ShouldReturn401WhenTokenMissing() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/v1/auth/me");
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean allowed = interceptor.preHandle(request, response, new Object());

        Assert.assertFalse(allowed);
        Assert.assertEquals(401, response.getStatus());
        Assert.assertEquals("Bearer", response.getHeader("WWW-Authenticate"));
        JsonNode body = objectMapper.readTree(response.getContentAsString());
        Assert.assertEquals(1003, body.get("code").asInt());
        Assert.assertEquals("未授权", body.get("message").asText());
        Assert.assertTrue(body.get("data").isNull());
        Assert.assertEquals("AUTH_DENIED", audit.last().getAction());
        Assert.assertEquals("DENIED", audit.last().getResult());
        Assert.assertTrue(audit.last().getDetail().contains("MISSING_TOKEN"));
        Assert.assertNull(BpmTenantContext.get());
    }

    @Test
    public void apiV1ShouldRejectInvalidTokenAndSystemMismatch() throws Exception {
        MockHttpServletRequest invalid = request("GET", "/api/v1/auth/me");
        invalid.addHeader("Authorization", "Bearer bad-token");
        MockHttpServletResponse response1 = new MockHttpServletResponse();
        Assert.assertFalse(interceptor.preHandle(invalid, response1, new Object()));
        Assert.assertEquals(401, response1.getStatus());
        Assert.assertEquals("DENIED", audit.last().getResult());
        Assert.assertEquals("bad-token", authService.lastRawToken);
        Assert.assertNull(authService.lastExpectedSystemCode);

        MockHttpServletRequest mismatch = request("GET", "/api/v1/auth/me");
        mismatch.addHeader("Authorization", "Bearer good-token");
        mismatch.addHeader("X-BPM-System-Code", "OTHER");
        MockHttpServletResponse response2 = new MockHttpServletResponse();
        Assert.assertFalse(interceptor.preHandle(mismatch, response2, new Object()));
        Assert.assertEquals(401, response2.getStatus());
        Assert.assertEquals("OTHER", authService.lastExpectedSystemCode);
        Assert.assertTrue(audit.last().getDetail().contains("SYSTEM_MISMATCH"));
    }

    @Test
    public void apiV1ShouldSetTenantAndAuditAccessOnSuccess() throws Exception {
        authService.principals.put("good-token", principal("SYS_A", "T1"));
        MockHttpServletRequest request = request("GET", "/api/v1/auth/me");
        request.addHeader("Authorization", "Bearer good-token");
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean allowed = interceptor.preHandle(request, response, new Object());

        Assert.assertTrue(allowed);
        Assert.assertEquals("SYS_A", BpmTenantContext.currentSystemCode());
        Assert.assertEquals(200, response.getStatus());
        interceptor.afterCompletion(request, response, new Object(), null);
        Assert.assertNull(BpmTenantContext.get());
        Assert.assertEquals("API_ACCESS", audit.last().getAction());
        Assert.assertEquals("SUCCESS", audit.last().getResult());
        Assert.assertEquals("SYS_A", audit.last().getSystemCode());
        Assert.assertEquals("T1", audit.last().getTokenId());
        Assert.assertTrue(audit.last().getDetail().contains("status=200"));

        // 响应异常时审计为 ERROR
        authService.principals.put("good-token", principal("SYS_A", "T1"));
        MockHttpServletRequest req2 = request("GET", "/api/v1/auth/me");
        req2.addHeader("Authorization", "Bearer good-token");
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        interceptor.preHandle(req2, res2, new Object());
        res2.setStatus(500);
        interceptor.afterCompletion(req2, res2, new Object(), new RuntimeException("boom"));
        Assert.assertEquals("ERROR", audit.last().getResult());
        Assert.assertNull(BpmTenantContext.get());
    }

    @Test
    public void apiV1ShouldAuditFirstForwardedIpForDeniedRequest() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/v1/auth/me");
        request.addHeader("X-Forwarded-For", "10.1.2.3, 10.0.0.1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        Assert.assertFalse(interceptor.preHandle(request, response, new Object()));
        Assert.assertEquals("10.1.2.3", audit.last().getClientIp());
    }

    @Test
    public void restOperateShadowShouldAllowAndAuditAsShadowDenied() throws Exception {
        MockHttpServletRequest noToken = request("POST", "/restOperate/start");
        MockHttpServletResponse res1 = new MockHttpServletResponse();
        Assert.assertTrue(interceptor.preHandle(noToken, res1, new Object()));
        Assert.assertNull(BpmTenantContext.get());
        Assert.assertEquals("AUTH_DENIED", audit.last().getAction());
        Assert.assertEquals("SHADOW_DENIED", audit.last().getResult());
        Assert.assertTrue(audit.last().getDetail().contains("MISSING_TOKEN"));

        MockHttpServletRequest badToken = request("POST", "/restOperate/start");
        badToken.addHeader("Authorization", "Bearer bad");
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        Assert.assertTrue(interceptor.preHandle(badToken, res2, new Object()));
        Assert.assertEquals("SHADOW_DENIED", audit.last().getResult());
        Assert.assertTrue(audit.last().getDetail().contains("INVALID_TOKEN"));

        authService.principals.put("good", principal("SYS_R", "T2"));
        MockHttpServletRequest valid = request("POST", "/restOperate/start");
        valid.addHeader("Authorization", "Bearer good");
        MockHttpServletResponse res3 = new MockHttpServletResponse();
        Assert.assertTrue(interceptor.preHandle(valid, res3, new Object()));
        Assert.assertEquals("SYS_R", BpmTenantContext.currentSystemCode());
        interceptor.afterCompletion(valid, res3, new Object(), null);
        Assert.assertNull(BpmTenantContext.get());
        Assert.assertEquals("API_ACCESS", audit.last().getAction());
    }

    @Test
    public void restOperateEnforceShouldRejectWithoutValidCredential() throws Exception {
        interceptor = new BpmAuthInterceptor(authService, audit, new BpmAuthProperties("enforce"), objectMapper);

        MockHttpServletRequest noToken = request("POST", "/restOperate/start");
        MockHttpServletResponse res1 = new MockHttpServletResponse();
        Assert.assertFalse(interceptor.preHandle(noToken, res1, new Object()));
        Assert.assertEquals(401, res1.getStatus());
        Assert.assertEquals("DENIED", audit.last().getResult());
        Assert.assertTrue(audit.last().getDetail().contains("MISSING_TOKEN"));

        MockHttpServletRequest bad = request("POST", "/restOperate/start");
        bad.addHeader("Authorization", "Bearer bad");
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        Assert.assertFalse(interceptor.preHandle(bad, res2, new Object()));
        Assert.assertEquals(401, res2.getStatus());
        Assert.assertEquals("DENIED", audit.last().getResult());

        authService.principals.put("good", principal("SYS_E", "T3"));
        MockHttpServletRequest valid = request("POST", "/restOperate/start");
        valid.addHeader("Authorization", "Bearer good");
        MockHttpServletResponse res3 = new MockHttpServletResponse();
        Assert.assertTrue(interceptor.preHandle(valid, res3, new Object()));
        Assert.assertEquals("SYS_E", BpmTenantContext.currentSystemCode());
        interceptor.afterCompletion(valid, res3, new Object(), null);
    }

    @Test
    public void restOperateOffShouldBypassAndNotAudit() throws Exception {
        interceptor = new BpmAuthInterceptor(authService, audit, new BpmAuthProperties("off"), objectMapper);

        MockHttpServletRequest request = request("POST", "/restOperate/start");
        MockHttpServletResponse response = new MockHttpServletResponse();
        Assert.assertTrue(interceptor.preHandle(request, response, new Object()));
        Assert.assertEquals(0, audit.logs.size());
        Assert.assertNull(BpmTenantContext.get());
        Assert.assertEquals(0, authService.authenticateCalls);
    }

    @Test
    public void restOperateEnforceShouldAllowBrowserSession() throws Exception {
        interceptor = new BpmAuthInterceptor(authService, audit, new BpmAuthProperties("enforce"), objectMapper);

        MockHttpServletRequest request = request("GET", "/restOperate/start");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginUser", "ADMIN");
        request.setSession(session);
        MockHttpServletResponse response = new MockHttpServletResponse();

        Assert.assertTrue(interceptor.preHandle(request, response, new Object()));
        Assert.assertNull(BpmTenantContext.get());
        Assert.assertEquals(0, audit.logs.size());
        Assert.assertEquals(0, authService.authenticateCalls);
    }

    @Test
    public void publicTokenEndpointShouldPassWithoutToken() throws Exception {
        MockHttpServletRequest request = request("POST", "/api/v1/auth/token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        Assert.assertTrue(interceptor.preHandle(request, response, new Object()));
        Assert.assertEquals(0, audit.logs.size());
        Assert.assertEquals(0, authService.authenticateCalls);
    }

    @Test
    public void invalidAuthModeShouldFallbackToShadow() {
        Assert.assertEquals(BpmAuthMode.SHADOW, new BpmAuthProperties("invalid").resolvedMode());
        Assert.assertEquals(BpmAuthMode.SHADOW, new BpmAuthProperties(null).resolvedMode());
        Assert.assertEquals(BpmAuthMode.ENFORCE, new BpmAuthProperties(" ENFORCE ").resolvedMode());
        Assert.assertEquals(BpmAuthMode.OFF, new BpmAuthProperties("off").resolvedMode());
        Assert.assertEquals(BpmAuthMode.SHADOW, BpmAuthMode.from("shadow"));
    }

    private static MockHttpServletRequest request(String method, String path) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRequestURI(path);
        request.setContextPath("");
        request.setRemoteAddr("127.0.0.1");
        return request;
    }

    private static BpmAuthPrincipal principal(String systemCode, String tokenId) {
        BpmAuthPrincipal p = new BpmAuthPrincipal();
        p.setSystemCode(systemCode);
        p.setTokenId(tokenId);
        p.setTokenType("ACCESS");
        p.setAuthType("TOKEN");
        p.setScopes(new LinkedHashSet<String>(java.util.Arrays.asList("*")));
        p.setExpiresAt(new Date(System.currentTimeMillis() + 60000L));
        return p;
    }

    /**
     * 拦截器单测用鉴权服务替身。
     */
    private static class StubAuthService implements BpmAuthService {
        private final Map<String, BpmAuthPrincipal> principals = new HashMap<String, BpmAuthPrincipal>();
        private int authenticateCalls;
        private String lastRawToken;
        private String lastExpectedSystemCode;

        @Override
        public BpmAuthPrincipal authenticate(String rawToken, String expectedSystemCode, String clientIp) {
            authenticateCalls++;
            lastRawToken = rawToken;
            lastExpectedSystemCode = expectedSystemCode;
            BpmAuthPrincipal principal = principals.get(rawToken);
            if (principal == null) {
                return null;
            }
            if (expectedSystemCode != null && !expectedSystemCode.equalsIgnoreCase(principal.getSystemCode())) {
                return null;
            }
            return principal;
        }

        @Override
        public BpmSystemRegisteredVo registerSystem(BpmSystemRegisterRequest request, String operator) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<BpmSystemVo> listSystems() {
            throw new UnsupportedOperationException();
        }

        @Override
        public BpmTokenIssuedVo issueToken(String systemCode, BpmTokenIssueRequest request, String operator) {
            throw new UnsupportedOperationException();
        }

        @Override
        public BpmTokenIssuedVo rotateToken(String tokenId, String operator) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean revokeToken(String tokenId, String operator) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<BpmTokenVo> listTokens(String systemCode) {
            throw new UnsupportedOperationException();
        }

        @Override
        public BpmAuthTokenVo exchangeToken(BpmTokenExchangeRequest request, String clientIp) {
            throw new UnsupportedOperationException();
        }
    }
}