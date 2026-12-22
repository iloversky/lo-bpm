package com.cxt.api.common;

import com.cxt.entity.User;

import jakarta.servlet.http.HttpSession;

/**
 * 新增 /api/** 接口读取当前登录人的工具。
 *
 * <p>登录成功时存量 {@code UserController} 把 {@link User} 写入会话属性
 * {@code loginUser}；新增接口统一由此取登录名（C-04 口径：登录名如 ADMIN），
 * 不信任前端传入的用户名参数，避免越权查询/操作他人数据。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public final class SessionUserHelper {

    /** 会话中登录用户属性名（与存量登录逻辑一致） */
    public static final String LOGIN_USER_ATTR = "loginUser";

    /**
     * 私有构造函数，禁止实例化。
     */
    private SessionUserHelper() {
    }

    /**
     * 读取当前会话登录名。
     *
     * @param session HttpSession，可为 null
     * @return 登录名（已 trim）；未登录或取不到时返回 null
     */
    public static String loginUserName(HttpSession session) {
        if (session == null) {
            return null;
        }
        Object attribute = session.getAttribute(LOGIN_USER_ATTR);
        if (attribute instanceof User) {
            return trimToNull(((User) attribute).getUserName());
        }
        if (attribute instanceof String) {
            return trimToNull((String) attribute);
        }
        return null;
    }

    /**
     * 空白字符串归一为 null。
     *
     * @param value 原始文本
     * @return 去空白后的文本，空白则为 null
     */
    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
