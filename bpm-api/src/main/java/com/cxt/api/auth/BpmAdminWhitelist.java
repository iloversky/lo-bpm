package com.cxt.api.auth;

/**
 * B-01 管理端白名单判定。
 *
 * <p>沿用首页管理员白名单口径：环境变量 BPM_ADMIN_USERS 优先，其次 HOME_ADMIN_USERS，
 * 均未配置时本地默认 ADMIN（大小写不敏感，逗号分隔）。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public final class BpmAdminWhitelist {

    private static final String BPM_ADMIN_USERS_ENV = "BPM_ADMIN_USERS";
    private static final String BPM_OPS_ADMIN_USERS_ENV = "BPM_OPS_ADMIN_USERS";
    private static final String HOME_ADMIN_USERS_ENV = "HOME_ADMIN_USERS";
    private static final String DEFAULT_ADMIN_USER = "ADMIN";

    private BpmAdminWhitelist() {
    }

    /**
     * Q-27 流程运维管理员判定：BPM_OPS_ADMIN_USERS 优先；未配置时回退通用管理白名单。
     */
    public static boolean isOpsAdmin(String loginUser) {
        if (loginUser == null || loginUser.trim().isEmpty()) {
            return false;
        }
        String configured = System.getenv(BPM_OPS_ADMIN_USERS_ENV);
        if (configured != null && !configured.trim().isEmpty()) {
            for (String item : configured.split(",")) {
                if (item.trim().equalsIgnoreCase(loginUser.trim())) {
                    return true;
                }
            }
            return false;
        }
        return isAdmin(loginUser);
    }

    /**
     * 判断登录人是否为管理员。
     *
     * @param loginUser 会话登录名
     * @return true 表示允许访问管理接口
     */
    public static boolean isAdmin(String loginUser) {
        if (loginUser == null || loginUser.trim().isEmpty()) {
            return false;
        }
        String configured = System.getenv(BPM_ADMIN_USERS_ENV);
        if (configured == null || configured.trim().isEmpty()) {
            configured = System.getenv(HOME_ADMIN_USERS_ENV);
        }
        if (configured == null || configured.trim().isEmpty()) {
            configured = DEFAULT_ADMIN_USER;
        }
        for (String item : configured.split(",")) {
            if (item.trim().equalsIgnoreCase(loginUser.trim())) {
                return true;
            }
        }
        return false;
    }
}