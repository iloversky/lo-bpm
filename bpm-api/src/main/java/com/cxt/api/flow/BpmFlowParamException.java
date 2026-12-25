package com.cxt.api.flow;

/**
 * 流程接口请求参数错误，统一映射为 HTTP 400 + code 1001。
 */
public class BpmFlowParamException extends RuntimeException {
    public BpmFlowParamException(String message) {
        super(message);
    }
}