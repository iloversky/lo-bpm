package com.cxt.entity;

import java.io.Serializable;
import java.util.Date;

/**
 * 任务超时状态与创建时工作日历快照（B-04）。
 */
public class BpmTaskTimeout implements Serializable {
    private static final long serialVersionUID = 1L;
    private String id;
    private String systemCode;
    private String taskId;
    private String procInstId;
    private String nodeId;
    private String nodeName;
    private String assignee;
    private String calendarId;
    private String calendarCode;
    private Integer calendarVersion;
    private String calendarSnapshot;
    private Date startAt;
    private Date timeoutAt;
    private Date nextActionAt;
    private String status;
    private Integer remindEnabled;
    private Integer remindMaxCount;
    private Integer remindIntervalMinutes;
    private Integer remindCount;
    private Date lastRemindAt;
    private Integer escalateEnabled;
    private Integer escalationDone;
    private String escalationExpression;
    private Integer autoPassEnabled;
    private Integer version;
    private Date createdAt;
    private Date updatedAt;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getSystemCode() { return systemCode; }
    public void setSystemCode(String systemCode) { this.systemCode = systemCode; }
    public String getTaskId() { return taskId; }
    public void setTaskId(String taskId) { this.taskId = taskId; }
    public String getProcInstId() { return procInstId; }
    public void setProcInstId(String procInstId) { this.procInstId = procInstId; }
    public String getNodeId() { return nodeId; }
    public void setNodeId(String nodeId) { this.nodeId = nodeId; }
    public String getNodeName() { return nodeName; }
    public void setNodeName(String nodeName) { this.nodeName = nodeName; }
    public String getAssignee() { return assignee; }
    public void setAssignee(String assignee) { this.assignee = assignee; }
    public String getCalendarId() { return calendarId; }
    public void setCalendarId(String calendarId) { this.calendarId = calendarId; }
    public String getCalendarCode() { return calendarCode; }
    public void setCalendarCode(String calendarCode) { this.calendarCode = calendarCode; }
    public Integer getCalendarVersion() { return calendarVersion; }
    public void setCalendarVersion(Integer calendarVersion) { this.calendarVersion = calendarVersion; }
    public String getCalendarSnapshot() { return calendarSnapshot; }
    public void setCalendarSnapshot(String calendarSnapshot) { this.calendarSnapshot = calendarSnapshot; }
    public Date getStartAt() { return startAt; }
    public void setStartAt(Date startAt) { this.startAt = startAt; }
    public Date getTimeoutAt() { return timeoutAt; }
    public void setTimeoutAt(Date timeoutAt) { this.timeoutAt = timeoutAt; }
    public Date getNextActionAt() { return nextActionAt; }
    public void setNextActionAt(Date nextActionAt) { this.nextActionAt = nextActionAt; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getRemindEnabled() { return remindEnabled; }
    public void setRemindEnabled(Integer remindEnabled) { this.remindEnabled = remindEnabled; }
    public Integer getRemindMaxCount() { return remindMaxCount; }
    public void setRemindMaxCount(Integer remindMaxCount) { this.remindMaxCount = remindMaxCount; }
    public Integer getRemindIntervalMinutes() { return remindIntervalMinutes; }
    public void setRemindIntervalMinutes(Integer remindIntervalMinutes) { this.remindIntervalMinutes = remindIntervalMinutes; }
    public Integer getRemindCount() { return remindCount; }
    public void setRemindCount(Integer remindCount) { this.remindCount = remindCount; }
    public Date getLastRemindAt() { return lastRemindAt; }
    public void setLastRemindAt(Date lastRemindAt) { this.lastRemindAt = lastRemindAt; }
    public Integer getEscalateEnabled() { return escalateEnabled; }
    public void setEscalateEnabled(Integer escalateEnabled) { this.escalateEnabled = escalateEnabled; }
    public Integer getEscalationDone() { return escalationDone; }
    public void setEscalationDone(Integer escalationDone) { this.escalationDone = escalationDone; }
    public String getEscalationExpression() { return escalationExpression; }
    public void setEscalationExpression(String escalationExpression) { this.escalationExpression = escalationExpression; }
    public Integer getAutoPassEnabled() { return autoPassEnabled; }
    public void setAutoPassEnabled(Integer autoPassEnabled) { this.autoPassEnabled = autoPassEnabled; }
    public Integer getVersion() { return version; }
    public void setVersion(Integer version) { this.version = version; }
    public Date getCreatedAt() { return createdAt; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }
    public Date getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Date updatedAt) { this.updatedAt = updatedAt; }

    public boolean flag(Integer value) {
        return value != null && value.intValue() == 1;
    }
}