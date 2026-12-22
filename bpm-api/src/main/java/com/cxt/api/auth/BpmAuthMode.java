package com.cxt.api.auth;

/**
 * 存量 /restOperate/** 鉴权灰度模式（B-01）。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public enum BpmAuthMode {

    /** 不校验 Token，保持存量外部接口行为 */
    OFF,

    /** 只观察：校验失败放行并记录 SHADOW_DENIED 审计 */
    SHADOW,

    /** 强制：/restOperate/** 需要有效 Token 或有效浏览器 Session */
    ENFORCE;

    /**
     * 解析配置值；空或无法识别时回退 SHADOW（保守兼容存量接口）。
     *
     * @param value 配置值
     * @return 模式
     */
    public static BpmAuthMode from(String value) {
        if (value == null) {
            return SHADOW;
        }
        String normalized = value.trim().toUpperCase();
        for (BpmAuthMode mode : values()) {
            if (mode.name().equals(normalized)) {
                return mode;
            }
        }
        return SHADOW;
    }
}