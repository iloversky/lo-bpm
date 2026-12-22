package com.cxt.entity;

/**
 * Created by 1 on 2019/5/8.
 * 流程实例对象实体
 */
public class ProcInstance {
    private String procInstId;
    private String systemName;
    private String procName;
    private String startUser;
    private String busKey;
    private String submitUser;
    private String startTime;
    private String endTime;
    private String curNode;
    private String runStat;
    private String modelId;
    /** 模型格式标识（ACT_RE_MODEL.CATEGORY_：'bpmn2'=新版设计器，其它/null=旧设计器） */
    private String modelCategory;
    private String count;

    private String curNodeId; // 当前节点 ID
    private String currUser; // 当前处理人

    private String procDefId;

    private String undoUsers; // 会签结束后，未处理的用户，多个以逗号隔开

    public String getCount() {
        return count;
    }

    public void setCount(String count) {
        this.count = count;
    }

    public String getProcInstId() {
        return procInstId;
    }

    public void setProcInstId(String procInstId) {
        this.procInstId = procInstId;
    }

    public String getSystemName() {
        return systemName;
    }

    public void setSystemName(String systemName) {
        this.systemName = systemName;
    }

    public String getProcName() {
        return procName;
    }

    public void setProcName(String procName) {
        this.procName = procName;
    }

    public String getStartUser() {
        return startUser;
    }

    public void setStartUser(String startUser) {
        this.startUser = startUser;
    }

    public String getSubmitUser() {
        return submitUser;
    }

    public void setSubmitUser(String submitUser) {
        this.submitUser = submitUser;
    }

    public String getCurNode() {
        return curNode;
    }

    public void setCurNode(String curNode) {
        this.curNode = curNode;
    }

    public String getCurrUser() {
        return currUser;
    }

    public void setCurrUser(String currUser) {
        this.currUser = currUser;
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

    public String getBusKey() {
        return busKey;
    }

    public void setBusKey(String busKey) {
        this.busKey = busKey;
    }

    public String getRunStat() {
        return runStat;
    }

    public void setRunStat(String runStat) {
        this.runStat = runStat;
    }

    public String getModelId() {
        return modelId;
    }

    public void setModelId(String modelId) {
        this.modelId = modelId;
    }

    public String getModelCategory() {
        return modelCategory;
    }

    public void setModelCategory(String modelCategory) {
        this.modelCategory = modelCategory;
    }

    public String getCurNodeId() {
        return curNodeId;
    }

    public void setCurNodeId(String curNodeId) {
        this.curNodeId = curNodeId;
    }

    public String getProcDefId() {
        return procDefId;
    }

    public void setProcDefId(String procDefId) {
        this.procDefId = procDefId;
    }

    public String getUndoUsers() {
        return undoUsers;
    }

    public void setUndoUsers(String undoUsers) {
        this.undoUsers = undoUsers;
    }
}
