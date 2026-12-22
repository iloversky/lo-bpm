package com.cxt.vo;

/**
 * 审批过的流程 VO
 */
public class ApprovedVo {

    private String procDefId; // 流程定义 ID

    private String busKey; // 业务单据号

    private String procInstId; // 流程实例 ID

    private String currNodeId;

    private String currNodeName; // 当前节点

    private String startUser; // 启动用户

    private String currUser; // 当前处理用户

    private String createTime; // 工单创建时间

    private String startTime; // 任务开始时间

    private String endTime; // 任务结束时间

    private String submitUser; // 提交人

    public String getProcDefId() {
        return procDefId;
    }

    public void setProcDefId(String procDefId) {
        this.procDefId = procDefId;
    }

    public String getBusKey() {
        return busKey;
    }

    public void setBusKey(String busKey) {
        this.busKey = busKey;
    }

    public String getProcInstId() {
        return procInstId;
    }

    public void setProcInstId(String procInstId) {
        this.procInstId = procInstId;
    }

    public String getCurrNodeId() {
        return currNodeId;
    }

    public void setCurrNodeId(String currNodeId) {
        this.currNodeId = currNodeId;
    }

    public String getCurrNodeName() {
        return currNodeName;
    }

    public void setCurrNodeName(String currNodeName) {
        this.currNodeName = currNodeName;
    }

    public String getStartUser() {
        return startUser;
    }

    public void setStartUser(String startUser) {
        this.startUser = startUser;
    }

    public String getCurrUser() {
        return currUser;
    }

    public void setCurrUser(String currUser) {
        this.currUser = currUser;
    }

    public String getCreateTime() {
        return createTime;
    }

    public void setCreateTime(String createTime) {
        this.createTime = createTime;
    }

    public String getStartTime() {
        return startTime;
    }

    public void setStartTime(String startTime) {
        this.startTime = startTime;
    }

    public String getEndTime() {
        return endTime;
    }

    public void setEndTime(String endTime) {
        this.endTime = endTime;
    }

    public String getSubmitUser() {
        return submitUser;
    }

    public void setSubmitUser(String submitUser) {
        this.submitUser = submitUser;
    }
}
