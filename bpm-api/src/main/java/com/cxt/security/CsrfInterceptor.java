package com.cxt.security;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;

/**
 * Q-12 状态变更 CSRF 防护（Cookie + Header 双提交）。
 *
 * <p>安全方法（GET/HEAD/OPTIONS）下发 XSRF-TOKEN Cookie；状态变更方法
 * （POST/PUT/DELETE/PATCH）要求请求头 X-XSRF-TOKEN 与 Cookie 一致，否则 403。</p>
 */
@Component
public class CsrfInterceptor implements HandlerInterceptor {

    public static final String COOKIE_NAME = "XSRF-TOKEN";
    public static final String HEADER_NAME = "X-XSRF-TOKEN";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Set<String> SAFE_METHODS = new HashSet<String>();

    static {
        SAFE_METHODS.add("GET");
        SAFE_METHODS.add("HEAD");
        SAFE_METHODS.add("OPTIONS");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String method = request.getMethod() == null ? "GET" : request.getMethod().toUpperCase();
        // 外部系统携带 Bearer Token / API Key 调用 /api/v1/flow/** 时不属于浏览器会话，跳过 CSRF
        String servletPath = request.getServletPath();
        if (servletPath != null && servletPath.startsWith("/api/v1/flow")
                && (request.getHeader("Authorization") != null || request.getHeader("X-API-Key") != null)) {
            return true;
        }
        String cookieToken = cookieValue(request);
        if (SAFE_METHODS.contains(method)) {
            if (cookieToken == null || cookieToken.isEmpty()) {
                String token = generateToken();
                response.addHeader("Set-Cookie",
                        COOKIE_NAME + "=" + token + "; Path=/; SameSite=Lax");
            }
            return true;
        }
        String headerToken = request.getHeader(HEADER_NAME);
        if (cookieToken != null && !cookieToken.isEmpty() && headerToken != null
                && MessageDigest.isEqual(cookieToken.getBytes(StandardCharsets.UTF_8),
                headerToken.getBytes(StandardCharsets.UTF_8))) {
            return true;
        }
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":403,\"data\":null,\"message\":\"CSRF 校验失败，请刷新页面后重试\"}");
        return false;
    }

    private static String cookieValue(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (COOKIE_NAME.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private static String generateToken() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}