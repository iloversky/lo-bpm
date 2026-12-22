package com.cxt.api.approval;

/**
 * B-03 签批语义异常。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmApprovalException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    public static final int CODE_INVALID_CONFIG = 3101;
    public static final int CODE_INVALID_INPUT = 3102;

    private final int code;

    public BpmApprovalException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}