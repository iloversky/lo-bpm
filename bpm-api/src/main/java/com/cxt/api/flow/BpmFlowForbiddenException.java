package com.cxt.api.flow;

/**
 * 流程资源授权不足，统一映射为 HTTP 403 + code 1004。
 */
public class BpmFlowForbiddenException extends RuntimeException {
    public BpmFlowForbiddenException(String message) {
        super(message);
    }
}