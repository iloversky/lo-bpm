package com.cxt.api.dto;

/**
 * 发起人终止流程请求体，对应 POST /api/my/terminate。
 *
 * <p>只接收流程实例号与终止原因；操作人固定取会话登录人，不接受前端传入。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public class TerminateRequest {

    /** 流程实例号（必填） */
    private String procInstId;

    /** 终止原因（选填，空时记录默认原因） */
    private String comment;

    public String getProcInstId() {
        return procInstId;
    }

    public void setProcInstId(String procInstId) {
        this.procInstId = procInstId;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }
}
