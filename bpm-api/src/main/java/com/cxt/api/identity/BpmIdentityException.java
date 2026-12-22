package com.cxt.api.identity;

/**
 * B-02 参与者解析异常。code 用于接口响应与日志追踪。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmIdentityException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public static final int CODE_INVALID_EXPRESSION = 3001;
    public static final int CODE_NOT_FOUND = 3002;
    public static final int CODE_REMOTE_ERROR = 3003;
    public static final int CODE_CIRCUIT_OPEN = 3004;
    public static final int CODE_EMPTY = 3005;
    public static final int CODE_CONFIG_ERROR = 3006;
    public static final int CODE_DISABLED = 3007;

    private final int code;

    public BpmIdentityException(int code, String message) {
        super(message);
        this.code = code;
    }

    public BpmIdentityException(int code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}