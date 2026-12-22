package com.cxt.entity;

import java.io.Serializable;
import java.util.Date;

/**
 * 超时事件与通知幂等记录（B-04）。
 */
public class BpmTimeoutEvent implements Serializable {
    private static final long serialVersionUID = 1L;
    private String id;
    private String systemCode;
    private String taskId;
    private String eventType;
    private Integer eventRound;
    private String targetUser;
    private String message;
    private String idempotencyKey;
    private Date createdAt;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getSystemCode() { return systemCode; }
    public void setSystemCode(String systemCode) { this.systemCode = systemCode; }
    public String getTaskId() { return taskId; }
    public void setTaskId(String taskId) { this.taskId = taskId; }
    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }
    public Integer getEventRound() { return eventRound; }
    public void setEventRound(Integer eventRound) { this.eventRound = eventRound; }
    public String getTargetUser() { return targetUser; }
    public void setTargetUser(String targetUser) { this.targetUser = targetUser; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public Date getCreatedAt() { return createdAt; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }
}