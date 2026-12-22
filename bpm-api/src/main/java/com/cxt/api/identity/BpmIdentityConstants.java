package com.cxt.api.identity;

/**
 * B-02 空审批人策略 / 身份接口枚举。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public final class BpmIdentityConstants {

    private BpmIdentityConstants() {
    }

    public static final String EMPTY_FAIL = "FAIL";
    public static final String EMPTY_AUTO_PASS = "AUTO_PASS";
    public static final String EMPTY_ADMIN_FALLBACK = "ADMIN_FALLBACK";

    public static final String AUTH_NONE = "NONE";
    public static final String AUTH_BASIC = "BASIC";
    public static final String AUTH_BEARER = "BEARER";
    public static final String AUTH_AK_SK = "AK_SK";
    public static final String AUTH_HMAC = "HMAC";

    public static String normalizeEmptyPolicy(String policy) {
        if (policy == null) {
            return EMPTY_FAIL;
        }
        String p = policy.trim().toUpperCase();
        if (EMPTY_AUTO_PASS.equals(p) || EMPTY_ADMIN_FALLBACK.equals(p)) {
            return p;
        }
        return EMPTY_FAIL;
    }
}