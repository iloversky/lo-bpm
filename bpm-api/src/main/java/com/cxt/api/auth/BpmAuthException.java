package com.cxt.api.auth;

/**
 * B-01 鉴权失败异常（对外统一映射 HTTP 401，不泄漏具体原因）。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmAuthException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public BpmAuthException(String message) {
        super(message);
    }
}