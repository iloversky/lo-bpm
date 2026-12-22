package com.cxt.api.auth;

import com.cxt.api.common.Result;
import com.cxt.api.common.ResultCodeEnum;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.service.BpmAuditService;
import com.cxt.api.service.BpmAuthService;
import com.cxt.api.service.impl.BpmFlowAuthorizationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;

/**
 * B-01 对外接口鉴权拦截器。
 *
 * <ul>
 *   <li>/api/v1/**（除 /api/v1/auth/token）：强制 Bearer Token，校验失败 HTTP 401 + 1003；</li>
 *   <li>/restOperate/**：按 AUTH_MODE=off|shadow|enforce 灰度；
 *       有效 Token 或浏览器 Session 可放行；shadow 对无凭证请求放行并记录 SHADOW_DENIED；enforce 返回 401；</li>
 *   <li>校验通过后把主体写入 {@link BpmTenantContext}，afterCompletion 清理并按结果写审计日志。</li>
 * </ul>
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
@Component
public class BpmAuthInterceptor implements HandlerInterceptor {

    private static final Logger LOGGER = LoggerFactory.getLogger(BpmAuthInterceptor.class);
    private static final String ATTR_PRINCIPAL = "bpm.auth.principal";
    private static final String ATTR_AUDIT_PATH = "bpm.auth.auditPath";

    private final BpmAuthService bpmAuthService;
    private final BpmAuditService bpmAuditService;
    private final BpmAuthProperties bpmAuthProperties;
    private final ObjectMapper objectMapper;

    @Autowired(required = false)
    private BpmRateLimiter rateLimiter;

    @Autowired(required = false)
    private BpmFlowAuthorizationService flowAuthorizationService;

    public BpmAuthInterceptor(BpmAuthService bpmAuthService,
                              BpmAuditService bpmAuditService,
                              BpmAuthProperties bpmAuthProperties,
                              ObjectMapper objectMapper) {
        this.bpmAuthService = bpmAuthService;
        this.bpmAuditService = bpmAuditService;
        this.bpmAuthProperties = bpmAuthProperties;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String path = pathOf(request);
        String method = request.getMethod();
        String clientIp = BpmAuthHttpUtils.clientIp(request);
        if (path.startsWith("/api/v1/")) {
            return handleApiV1(request, response, path, method, clientIp);
        }
        if (path.startsWith("/restOperate")) {
            return handleRestOperate(request, response, path, method, clientIp);
        }
        return true;
    }

    private boolean handleApiV1(HttpServletRequest request, HttpServletResponse response,
                                String path, String method, String clientIp) throws IOException {
        if ("/api/v1/auth/token".equals(path)) {
            return true;
        }
        String token = BpmAuthHttpUtils.extractBearer(request.getHeader(BpmAuthHttpUtils.HEADER_AUTHORIZATION));
        String expectedSystem = trimToNull(request.getHeader(BpmAuthHttpUtils.HEADER_SYSTEM_CODE));
        if (token == null) {
            deny(request, response, expectedSystem, null, path, method, clientIp, "MISSING_TOKEN", "DENIED");
            return false;
        }
        BpmAuthPrincipal principal = bpmAuthService.authenticate(token, expectedSystem, clientIp);
        if (principal == null) {
            deny(request, response, expectedSystem, null, path, method, clientIp,
                    expectedSystem == null ? "INVALID_TOKEN" : "INVALID_TOKEN_OR_SYSTEM_MISMATCH", "DENIED");
            return false;
        }
        if (rateLimiter != null && !rateLimiter.allow(principal.getSystemCode(), principal.getTokenId())) {
            denyStatus(request, response, principal.getSystemCode(), principal.getTokenId(), path, method,
                    clientIp, 429, ResultCodeEnum.BIZ_ERROR, "请求过于频繁，请稍后重试", "RATE_LIMITED");
            return false;
        }
        String requiredScope = requiredScope(path, method);
        if (requiredScope != null && !principal.hasScope(requiredScope)) {
            denyStatus(request, response, principal.getSystemCode(), principal.getTokenId(), path, method,
                    clientIp, 403, ResultCodeEnum.FORBIDDEN, ResultCodeEnum.FORBIDDEN.getMessage(), "SCOPE_DENIED:" + requiredScope);
            return false;
        }
        if (flowAuthorizationService != null
                && !flowAuthorizationService.isRequestAllowed(principal, path, request)) {
            denyStatus(request, response, principal.getSystemCode(), principal.getTokenId(), path, method,
                    clientIp, 403, ResultCodeEnum.FORBIDDEN, ResultCodeEnum.FORBIDDEN.getMessage(), "RESOURCE_DENIED");
            return false;
        }
        attach(request, principal, path);
        return true;
    }

    private boolean handleRestOperate(HttpServletRequest request, HttpServletResponse response,
                                      String path, String method, String clientIp) throws IOException {
        BpmAuthMode mode = bpmAuthProperties.resolvedMode();
        if (mode == BpmAuthMode.OFF) {
            return true;
        }
        String token = BpmAuthHttpUtils.extractBearer(request.getHeader(BpmAuthHttpUtils.HEADER_AUTHORIZATION));
        String expectedSystem = trimToNull(request.getHeader(BpmAuthHttpUtils.HEADER_SYSTEM_CODE));
        // Q-13：外部服务共享密钥（环境变量 BPM_EXTERNAL_API_KEY，请求头 X-API-Key）
        if (matchesExternalApiKey(request)) {
            BpmAuthPrincipal keyPrincipal = new BpmAuthPrincipal();
            keyPrincipal.setSystemCode("EXTERNAL_API_KEY");
            keyPrincipal.setAuthType("API_KEY");
            keyPrincipal.setTokenType("API_KEY");
            keyPrincipal.setScopes(java.util.Collections.singleton("*"));
            attach(request, keyPrincipal, path);
            return true;
        }
        if (token != null) {
            BpmAuthPrincipal principal = bpmAuthService.authenticate(token, expectedSystem, clientIp);
            if (principal != null) {
                if (rateLimiter != null && !rateLimiter.allow(principal.getSystemCode(), principal.getTokenId())) {
                    denyStatus(request, response, principal.getSystemCode(), principal.getTokenId(), path, method,
                            clientIp, 429, ResultCodeEnum.BIZ_ERROR, "请求过于频繁，请稍后重试", "RATE_LIMITED");
                    return false;
                }
                String requiredScope = requiredScope(path, method);
                if (requiredScope != null && !principal.hasScope(requiredScope)) {
                    denyStatus(request, response, principal.getSystemCode(), principal.getTokenId(), path, method,
                            clientIp, 403, ResultCodeEnum.FORBIDDEN, ResultCodeEnum.FORBIDDEN.getMessage(), "SCOPE_DENIED:" + requiredScope);
                    return false;
                }
                if (flowAuthorizationService != null
                        && !flowAuthorizationService.isRequestAllowed(principal, path, request)) {
                    denyStatus(request, response, principal.getSystemCode(), principal.getTokenId(), path, method,
                            clientIp, 403, ResultCodeEnum.FORBIDDEN, ResultCodeEnum.FORBIDDEN.getMessage(), "RESOURCE_DENIED");
                    return false;
                }
                attach(request, principal, path);
                return true;
            }
            if (mode == BpmAuthMode.SHADOW) {
                bpmAuditService.record(expectedSystem, null, "AUTH_DENIED", path, "SHADOW_DENIED",
                        path, method, clientIp, "AUTH_MODE=shadow;wouldStatus=401;reason=INVALID_TOKEN");
                return true;
            }
            deny(request, response, expectedSystem, null, path, method, clientIp, "INVALID_TOKEN", "DENIED");
            return false;
        }
        if (hasBrowserSession(request)) {
            // D4-02：浏览器管理端走 Session，外部系统走 B-01 Token
            return true;
        }
        if (mode == BpmAuthMode.SHADOW) {
            bpmAuditService.record(expectedSystem, null, "AUTH_DENIED", path, "SHADOW_DENIED",
                    path, method, clientIp, "AUTH_MODE=shadow;wouldStatus=401;reason=MISSING_TOKEN");
            return true;
        }
        deny(request, response, expectedSystem, null, path, method, clientIp, "MISSING_TOKEN", "DENIED");
        return false;
    }

    /** 四期 Q-19：按路径 + HTTP 方法推导所需 scope（* 通配放行）。 */
    public static String requiredScope(String path, String method) {
        if (path == null) {
            return null;
        }
        boolean read = "GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method) || "OPTIONS".equalsIgnoreCase(method);
        String prefix = null;
        String resource = null;
        if (path.startsWith("/api/v1/approval")) {
            prefix = "/api/v1/approval";
            resource = "approval";
        } else if (path.startsWith("/api/v1/definitions")) {
            prefix = "/api/v1/definitions";
            resource = "definition";
        } else if (path.startsWith("/api/v1/events")) {
            prefix = "/api/v1/events";
            resource = "event";
        } else if (path.startsWith("/api/v1/identity")) {
            prefix = "/api/v1/identity";
            resource = "identity";
        } else if (path.startsWith("/api/v1/timeout")) {
            prefix = "/api/v1/timeout";
            resource = "timeout";
        } else if (path.startsWith("/restOperate")) {
            prefix = "/restOperate";
            resource = "flow";
        }
        if (prefix == null) {
            return null;
        }
        return resource + (read ? ":read" : ":write");
    }

    private void denyStatus(HttpServletRequest request, HttpServletResponse response,
                            String systemCode, String tokenId, String path, String method,
                            String clientIp, int status, ResultCodeEnum code, String message,
                            String reason) throws IOException {
        try {
            bpmAuditService.record(systemCode, tokenId, "AUTH_DENIED", path, "DENIED",
                    path, method, clientIp, "reason=" + reason + ";status=" + status);
        } catch (Exception e) {
            LOGGER.warn("记录鉴权拒绝审计异常：{}", e.getMessage());
        }
        response.setStatus(status);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(Result.fail(code, message)));
    }

    private void attach(HttpServletRequest request, BpmAuthPrincipal principal, String path) {
        BpmTenantContext.set(principal);
        request.setAttribute(ATTR_PRINCIPAL, principal);
        request.setAttribute(ATTR_AUDIT_PATH, path);
    }

    private void deny(HttpServletRequest request, HttpServletResponse response,
                      String systemCode, String tokenId, String path, String method,
                      String clientIp, String reason, String result) throws IOException {
        try {
            bpmAuditService.record(systemCode, tokenId, "AUTH_DENIED", path, result,
                    path, method, clientIp, "reason=" + reason);
        } catch (Exception e) {
            LOGGER.warn("记录鉴权失败审计异常：{}", e.getMessage());
        }
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setHeader("WWW-Authenticate", "Bearer");
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(Result.fail(ResultCodeEnum.UNAUTHORIZED)));
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        BpmTenantContext.clear();
        Object attr = request.getAttribute(ATTR_PRINCIPAL);
        if (attr instanceof BpmAuthPrincipal) {
            BpmAuthPrincipal principal = (BpmAuthPrincipal) attr;
            Object pathAttr = request.getAttribute(ATTR_AUDIT_PATH);
            String path = pathAttr == null ? pathOf(request) : String.valueOf(pathAttr);
            int status = response.getStatus();
            String result = status >= 200 && status < 400 ? "SUCCESS" : "ERROR";
            try {
                bpmAuditService.record(principal.getSystemCode(), principal.getTokenId(),
                        "API_ACCESS", path, result, path, request.getMethod(),
                        BpmAuthHttpUtils.clientIp(request), "status=" + status);
            } catch (Exception e) {
                LOGGER.warn("记录接口访问审计异常：{}", e.getMessage());
            }
        }
    }

    private static boolean hasBrowserSession(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session != null && session.getAttribute(SessionUserHelper.LOGIN_USER_ATTR) != null;
    }

    private static String pathOf(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri == null) {
            return "";
        }
        String ctx = request.getContextPath();
        if (ctx != null && !ctx.isEmpty() && uri.startsWith(ctx)) {
            return uri.substring(ctx.length());
        }
        return uri;
    }

    private static boolean matchesExternalApiKey(HttpServletRequest request) {
        String supplied = trimToNull(request.getHeader("X-API-Key"));
        if (supplied == null) {
            return false;
        }
        String expected = trimToNull(System.getProperty("bpm.auth.api-key"));
        if (expected == null) {
            expected = trimToNull(System.getenv("BPM_EXTERNAL_API_KEY"));
        }
        if (expected == null) {
            return false;
        }
        return java.security.MessageDigest.isEqual(
                supplied.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                expected.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}