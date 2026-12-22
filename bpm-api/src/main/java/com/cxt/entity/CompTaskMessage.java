package com.cxt.entity;

import java.util.Date;

/**
 * Created by 1 on 2019/6/13.
 * 已办任务实体类
 */
public class CompTaskMessage {
    private String busKey;
    private String procName;
    private String taskName;
    private String commentMsg;
    private Date startTime;
    private Date endTime;

    public CompTaskMessage(String busKey, String procName, String taskName, String commentMsg,
                           Date startTime, Date endTime) {
        this.busKey = busKey;
        this.procName = procName;
        this.taskName = taskName;
        this.commentMsg = commentMsg;
        this.startTime = startTime;
        this.endTime = endTime;
    }

    public CompTaskMessage() {

    }

    public String getBusKey() {
        return busKey;
    }

    public void setBusKey(String busKey) {
        this.busKey = busKey;
    }

    public String getProcName() {
        return procName;
    }

    public void setProcName(String procName) {
        this.procName = procName;
    }

    public String getTaskName() {
        return taskName;
    }

    public void setTaskName(String taskName) {
        this.taskName = taskName;
    }

    public String getCommentMsg() {
        return commentMsg;
    }

    public void setCommentMsg(String commentMsg) {
        this.commentMsg = commentMsg;
    }

    public Date getStartTime() {
        return startTime;
    }

    public void setStartTime(Date startTime) {
        this.startTime = startTime;
    }

    public Date getEndTime() {
        return endTime;
    }

    public void setEndTime(Date endTime) {
        this.endTime = endTime;
    }
}
