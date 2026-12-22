package com.cxt.vo;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.util.Date;

/**
 * 首页超时待办（U-18）。
 *
 * <p>只有设计器节点配置「到期日期」并写入 ACT_RU_TASK.DUE_DATE_ 的任务才可能出现；
 * DUE_DATE_ 为空的任务不算超时，不返回。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public class HomeTimeoutTodoVo {

    private String taskId;

    private String procInstId;

    private String procName;

    private String busKey;

    private String nodeName;

    private String assignee;

    private String systemName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date dueDate;

    /** 超时小时数（now - dueDate，向下取整） */
    private long overdueHours;

    public String getTaskId() {
        return taskId;
    }

    public void setTaskId(String taskId) {
        this.taskId = taskId;
    }

    public String getProcInstId() {
        return procInstId;
    }

    public void setProcInstId(String procInstId) {
        this.procInstId = procInstId;
    }

    public String getProcName() {
        return procName;
    }

    public void setProcName(String procName) {
        this.procName = procName;
    }

    public String getBusKey() {
        return busKey;
    }

    public void setBusKey(String busKey) {
        this.busKey = busKey;
    }

    public String getNodeName() {
        return nodeName;
    }

    public void setNodeName(String nodeName) {
        this.nodeName = nodeName;
    }

    public String getAssignee() {
        return assignee;
    }

    public void setAssignee(String assignee) {
        this.assignee = assignee;
    }

    public String getSystemName() {
        return systemName;
    }

    public void setSystemName(String systemName) {
        this.systemName = systemName;
    }

    public Date getCreateTime() {
        return createTime;
    }

    public void setCreateTime(Date createTime) {
        this.createTime = createTime;
    }

    public Date getDueDate() {
        return dueDate;
    }

    public void setDueDate(Date dueDate) {
        this.dueDate = dueDate;
    }

    public long getOverdueHours() {
        return overdueHours;
    }

    public void setOverdueHours(long overdueHours) {
        this.overdueHours = overdueHours;
    }
}
