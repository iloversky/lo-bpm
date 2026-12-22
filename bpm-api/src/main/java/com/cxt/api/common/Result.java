package com.cxt.api.common;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.io.Serializable;

/**
 * 统一响应结构，供新增 /api/** JSON 接口使用。
 *
 * <p>序列化示例：{"code":0,"data":{...},"message":"ok"}。
 * 现有接口保持原返回格式（S/F、success/error、纯中文），本类不改动任何存量代码，
 * 仅作为新增接口与前端 axios 层之间的数据契约。</p>
 *
 * @param <T> 业务数据类型
 * @author WorkBuddy
 * @date 2026-12-14
 */
public class Result<T> implements Serializable {

    /** 序列化版本号 */
    private static final long serialVersionUID = 1L;

    /** 响应码：0=成功，非0=错误 */
    private Integer code;

    /** 业务数据，失败时为 null */
    private T data;

    /** 提示信息 */
    private String message;

    /**
     * 默认构造函数，供 JSON 反序列化使用。
     */
    public Result() {
    }

    /**
     * 全参构造函数。
     *
     * @param code    响应码
     * @param data    业务数据
     * @param message 提示信息
     */
    public Result(Integer code, T data, String message) {
        this.code = code;
        this.data = data;
        this.message = message;
    }

    /**
     * 构造成功响应（无数据）。
     *
     * @param <T> 业务数据类型
     * @return 成功响应
     */
    public static <T> Result<T> success() {
        return new Result<>(ResultCodeEnum.SUCCESS.getCode(), null, ResultCodeEnum.SUCCESS.getMessage());
    }

    /**
     * 构造成功响应（带数据）。
     *
     * @param data 业务数据
     * @param <T>  业务数据类型
     * @return 成功响应
     */
    public static <T> Result<T> success(T data) {
        return new Result<>(ResultCodeEnum.SUCCESS.getCode(), data, ResultCodeEnum.SUCCESS.getMessage());
    }

    /**
     * 构造成功响应（带数据与自定义提示）。
     *
     * @param data    业务数据
     * @param message 提示信息
     * @param <T>     业务数据类型
     * @return 成功响应
     */
    public static <T> Result<T> success(T data, String message) {
        return new Result<>(ResultCodeEnum.SUCCESS.getCode(), data, message);
    }

    /**
     * 构造失败响应（使用预定义错误码）。
     *
     * @param codeEnum 错误码枚举
     * @param <T>      业务数据类型
     * @return 失败响应
     */
    public static <T> Result<T> fail(ResultCodeEnum codeEnum) {
        return new Result<>(codeEnum.getCode(), null, codeEnum.getMessage());
    }

    /**
     * 构造失败响应（自定义提示，覆盖枚举默认提示）。
     *
     * @param codeEnum 错误码枚举
     * @param message  提示信息
     * @param <T>      业务数据类型
     * @return 失败响应
     */
    public static <T> Result<T> fail(ResultCodeEnum codeEnum, String message) {
        return new Result<>(codeEnum.getCode(), null, message);
    }

    /**
     * 判断响应是否成功。
     *
     * <p>标注 {@link JsonIgnore}：本方法供 Java 调用方使用，不作为 JSON 字段暴露，
     * 保证序列化结构与契约 {code,data,message} 严格一致。</p>
     *
     * @return 成功返回 true，否则返回 false
     */
    @JsonIgnore
    public boolean isSuccess() {
        return ResultCodeEnum.SUCCESS.getCode().equals(this.code);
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
     * 设置响应码。
     *
     * @param code 响应码
     */
    public void setCode(Integer code) {
        this.code = code;
    }

    /**
     * 获取业务数据。
     *
     * @return 业务数据
     */
    public T getData() {
        return data;
    }

    /**
     * 设置业务数据。
     *
     * @param data 业务数据
     */
    public void setData(T data) {
        this.data = data;
    }

    /**
     * 获取提示信息。
     *
     * @return 提示信息
     */
    public String getMessage() {
        return message;
    }

    /**
     * 设置提示信息。
     *
     * @param message 提示信息
     */
    public void setMessage(String message) {
        this.message = message;
    }

    @Override
    public String toString() {
        return "Result{code=" + code + ", data=" + data + ", message='" + message + "'}";
    }
}
