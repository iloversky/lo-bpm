package com.cxt.api.auth;

/**
 * 当前请求的租户上下文（B-01）。
 *
 * <p>仅由鉴权拦截器在 Token 校验通过后写入，请求结束在 afterCompletion 清理；
 * 业务代码通过 {@link #currentSystemCode()} 获取当前业务系统编码做租户隔离。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public final class BpmTenantContext {

    private static final ThreadLocal<BpmAuthPrincipal> HOLDER = new ThreadLocal<BpmAuthPrincipal>();

    private BpmTenantContext() {
    }

    public static void set(BpmAuthPrincipal principal) {
        if (principal == null) {
            HOLDER.remove();
        } else {
            HOLDER.set(principal);
        }
    }

    public static BpmAuthPrincipal get() {
        return HOLDER.get();
    }

    public static String currentSystemCode() {
        BpmAuthPrincipal principal = HOLDER.get();
        return principal == null ? null : principal.getSystemCode();
    }

    public static void clear() {
        HOLDER.remove();
    }
}