package com.cxt.api.common;

/**
 * 统一响应码枚举。
 *
 * <p>码段约定：0=成功；1000~1999=通用错误；2000~2999=业务校验错误。
 * 未登录场景仍由现有 SessionInterceptor 通过响应头 logStat=timeout 或 302 跳转处理，
 * 本枚举中的 NOT_LOGIN 仅用于新增 /api/** 接口在拦截器之外的兜底描述。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-14
 */
public enum ResultCodeEnum {

    /** 成功 */
    SUCCESS(0, "ok"),

    /** 参数错误（分页越界、必填缺失等） */
    PARAM_ERROR(1001, "参数错误"),

    /** 未登录（Session 失效兜底） */
    NOT_LOGIN(1002, "未登录"),

    /** 未授权（Token 缺失/无效/过期/吊销，统一不泄漏具体原因） */
    UNAUTHORIZED(1003, "未授权"),

    /** 无权限（已登录但不是管理员 / 权限范围不足） */
    FORBIDDEN(1004, "无权限"),

    /** 业务校验失败 */
    BIZ_ERROR(2001, "业务校验失败");

    /** 响应码 */
    private final Integer code;

    /** 提示信息 */
    private final String message;

    /**
     * 构造函数。
     *
     * @param code    响应码
     * @param message 提示信息
     */
    ResultCodeEnum(Integer code, String message) {
        this.code = code;
        this.message = message;
    }

    /**
     * 获取响应码。
     *
     * @return 响应码
     */
    public Integer getCode() {
        return code;
    }

    /**
     * 获取提示信息。
     *
     * @return 提示信息
     */
    public String getMessage() {
        return message;
    }
}
