package com.cxt.api.auth;

/**
 * B-01 请求客户端信息与 Header 解析工具。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public final class BpmAuthHttpUtils {

    public static final String HEADER_AUTHORIZATION = "Authorization";
    public static final String HEADER_SYSTEM_CODE = "X-BPM-System-Code";
    public static final String BEARER_PREFIX = "Bearer ";

    private BpmAuthHttpUtils() {
    }

    /**
     * 从 Authorization 头解析 Bearer Token。
     *
     * @param authorization Authorization 原值
     * @return Token 明文；缺失或格式不正确返回 null
     */
    public static String extractBearer(String authorization) {
        if (authorization == null) {
            return null;
        }
        String trimmed = authorization.trim();
        if (trimmed.length() <= BEARER_PREFIX.length()
                || !trimmed.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            return null;
        }
        String token = trimmed.substring(BEARER_PREFIX.length()).trim();
        return token.isEmpty() ? null : token;
    }

    /**
     * 提取客户端 IP（兼容反向代理头），限制长度 64。
     *
     * @param request HttpServletRequest
     * @return 客户端 IP
     */
    public static String clientIp(jakarta.servlet.http.HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String ip = firstNonBlank(request.getHeader("X-Forwarded-For"),
                request.getHeader("X-Real-IP"), request.getRemoteAddr());
        if (ip == null) {
            return null;
        }
        int comma = ip.indexOf(',');
        if (comma >= 0) {
            ip = ip.substring(0, comma);
        }
        ip = ip.trim();
        return ip.length() > 64 ? ip.substring(0, 64) : ip;
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.trim().isEmpty() && !"unknown".equalsIgnoreCase(value.trim())) {
                return value;
            }
        }
        return null;
    }
}