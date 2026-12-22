package com.cxt.api.common;

/**
 * 新增 /api/** 接口的统一参数校验工具。
 *
 * <p>校验失败时直接返回带 {@link ResultCodeEnum#PARAM_ERROR} 的 Result，
 * 避免各 Controller 重复拼装错误响应。本类为纯静态工具，不可实例化。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-14
 */
public final class ApiParamValidator {

    /** 空提示信息常量 */
    private static final String MESSAGE_PARAM_ERROR = "参数错误";

    /**
     * 私有构造函数，禁止实例化。
     */
    private ApiParamValidator() {
    }

    /**
     * 校验分页参数，失败时返回带 1001 错误码的 Result。
     *
     * @param pageParam 分页参数
     * @param <T>       业务数据类型
     * @return 校验通过返回 null，失败返回错误 Result
     */
    public static <T> Result<T> validatePage(PageParam pageParam) {
        if (pageParam == null || !pageParam.isValid()) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, MESSAGE_PARAM_ERROR);
        }
        return null;
    }

    /**
     * 校验必填字符串参数（非 null 且非空白）。
     *
     * @param value     待校验值
     * @param fieldName 字段名，用于提示
     * @param <T>       业务数据类型
     * @return 校验通过返回 null，失败返回错误 Result
     */
    public static <T> Result<T> requireNotBlank(String value, String fieldName) {
        if (value == null || value.trim().isEmpty()) {
            return Result.fail(ResultCodeEnum.PARAM_ERROR, fieldName + MESSAGE_PARAM_ERROR);
        }
        return null;
    }
}
