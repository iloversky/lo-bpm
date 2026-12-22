package com.cxt.vo;

/**
 * 待阅 / 已阅列表行（GET /api/my/read-todo、GET /api/my/read-done）。
 *
 * <p>字段与前端的 {@code ReadItem} 一一对应；时间字段交给前端格式化
 * （SQL 侧不做 to_char / date_format，保证 MySQL 8 与 PostgreSQL 通用）。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public class ReadRecordVo {

    /** 阅读记录 id（标记已阅时回传） */
    private String id;

    /** 标题（流程名 + 业务单号） */
    private String title;

    /** 知会来源类型 */
    private String ccType;

    /** 知会来源值 */
    private String ccValue;

    /** 来源流程实例 id */
    private String procInstId;

    /** 来源任务 id */
    private String taskId;

    /** 来源节点 id */
    private String nodeId;

    /** 来源节点名称 */
    private String nodeName;

    /** 业务单号 */
    private String busKey;

    /** 触发知会的办理人 */
    private String sender;

    /** 知会对象（登录名） */
    private String receiver;

    /** 阅读标记：N 未阅 / Y 已阅 */
    private String readFlag;

    /** 生成时间 */
    private String createTime;

    /** 已阅时间 */
    private String readTime;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getCcType() {
        return ccType;
    }

    public void setCcType(String ccType) {
        this.ccType = ccType;
    }

    public String getCcValue() {
        return ccValue;
    }

    public void setCcValue(String ccValue) {
        this.ccValue = ccValue;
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

    public String getBusKey() {
        return busKey;
    }

    public void setBusKey(String busKey) {
        this.busKey = busKey;
    }

    public String getSender() {
        return sender;
    }

    public void setSender(String sender) {
        this.sender = sender;
    }

    public String getReceiver() {
        return receiver;
    }

    public void setReceiver(String receiver) {
        this.receiver = receiver;
    }

    public String getReadFlag() {
        return readFlag;
    }

    public void setReadFlag(String readFlag) {
        this.readFlag = readFlag;
    }

    public String getCreateTime() {
        return createTime;
    }

    public void setCreateTime(String createTime) {
        this.createTime = createTime;
    }

    public String getReadTime() {
        return readTime;
    }

    public void setReadTime(String readTime) {
        this.readTime = readTime;
    }
}
