package com.cxt.api.support;

/**
 * 任务创建事件的知会上下文（U-15c）。
 *
 * <p>由 {@code CcTaskCreatedListener} 在 Flowable 事件里从 {@code TaskEntity} 抽取，
 * 交给 {@code CcNoticeService} 做纯业务处理：这样服务层不依赖任何引擎内部类，
 * 单测可直接构造本对象，不需要启动引擎。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public class CcTaskContext {

    /** 流程定义 id（key:version:id） */
    private String procDefId;

    /** 流程定义 key（不含版本） */
    private String procDefKey;

    /** 流程实例 id */
    private String procInstId;

    /** 任务 id */
    private String taskId;

    /** 节点 id（任务定义 key） */
    private String nodeId;

    /** 节点名称 */
    private String nodeName;

    /** 流程名称（取流程定义 name，取不到时由调用方传 key） */
    private String procName;

    /** 业务单号 */
    private String busKey;

    /** 当前任务办理人（即知会发送人） */
    private String assignee;

    /** 流程发起人登录名 */
    private String startUserId;

    /** 上一办理人（节点提交人），取不到为 null */
    private String submitUser;

    /** 流程变量读取器，供 VAR 类型知会解析取值 */
    private CcVariableReader variableReader;

    /**
     * 流程变量读取器：由监听器用当前执行实例实现，避免服务层接触引擎对象。
     */
    public interface CcVariableReader {

        /**
         * 读取流程变量。
         *
         * @param name 变量名
         * @return 变量值，不存在返回 null
         */
        Object read(String name);
    }

    /**
     * 读取流程变量（读取器为空时返回 null）。
     *
     * @param name 变量名
     * @return 变量值
     */
    public Object variable(String name) {
        if (variableReader == null || name == null || name.trim().isEmpty()) {
            return null;
        }
        return variableReader.read(name.trim());
    }

    public String getProcDefId() {
        return procDefId;
    }

    public void setProcDefId(String procDefId) {
        this.procDefId = procDefId;
    }

    public String getProcDefKey() {
        return procDefKey;
    }

    public void setProcDefKey(String procDefKey) {
        this.procDefKey = procDefKey;
    }

    public String getProcInstId() {
        return procInstId;
    }

    public void setProcInstId(String procInstId) {
        this.procInstId = procInstId;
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

    public String getNodeName() {
        return nodeName;
    }

    public void setNodeName(String nodeName) {
        this.nodeName = nodeName;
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

    public String getAssignee() {
        return assignee;
    }

    public void setAssignee(String assignee) {
        this.assignee = assignee;
    }

    public String getStartUserId() {
        return startUserId;
    }

    public void setStartUserId(String startUserId) {
        this.startUserId = startUserId;
    }

    public String getSubmitUser() {
        return submitUser;
    }

    public void setSubmitUser(String submitUser) {
        this.submitUser = submitUser;
    }

    public CcVariableReader getVariableReader() {
        return variableReader;
    }

    public void setVariableReader(CcVariableReader variableReader) {
        this.variableReader = variableReader;
    }

    @Override
    public String toString() {
        return "CcTaskContext{procDefKey=" + procDefKey + ", nodeId=" + nodeId + ", procInstId=" + procInstId
                + ", taskId=" + taskId + ", assignee=" + assignee + ", busKey=" + busKey + "}";
    }
}
