package com.cxt.vo;

/**
 * 流程追踪态中的单条审批意见 / 评论。
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public class DesignerCommentVo {

    /** 评论 id */
    private String id;

    /** 所属任务 id（流程级评论可能为空） */
    private String taskId;

    /** 所属节点 id（BPMN activityId / taskDefinitionKey，用于前端意见气泡定位） */
    private String nodeId;

    /** 评论人登录名 */
    private String userId;

    /** 评论时间（yyyy-MM-dd HH:mm:ss） */
    private String time;

    /** 评论内容 */
    private String message;

    /** 评论完整内容（与 message 一致，保留字段便于前端气泡展示） */
    private String fullMessage;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getTaskId() {
        return taskId;
    }

    public void setTaskId(String taskId) {
        this.taskId = taskId;
    }

    public String getNodeId() {
        return nodeId;
    }

    public void setNodeId(String nodeId) {
        this.nodeId = nodeId;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getTime() {
        return time;
    }

    public void setTime(String time) {
        this.time = time;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getFullMessage() {
        return fullMessage;
    }

    public void setFullMessage(String fullMessage) {
        this.fullMessage = fullMessage;
    }
}