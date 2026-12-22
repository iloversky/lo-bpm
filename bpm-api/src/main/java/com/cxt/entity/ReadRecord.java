package com.cxt.entity;

import java.util.Date;

/**
 * 知会阅读记录（表 act_cu_read_record）。
 *
 * <p>一行 = 某个流程实例的某个节点，向某个接收人生成的一条知会。
 * 由 {@code TASK_CREATED} 钩子写入，唯一键
 * {@code (proc_inst_id, node_id, receiver)} 保证回退重走时不重复打扰；
 * 用户「标记已阅」后 {@code read_flag} 置 Y 并记录 {@code read_time}。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public class ReadRecord {

    /** 未阅标记 */
    public static final String FLAG_UNREAD = "N";

    /** 已阅标记 */
    public static final String FLAG_READ = "Y";

    /** 主键 */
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
    private Date createTime;

    /** 已阅时间 */
    private Date readTime;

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

    public Date getCreateTime() {
        return createTime;
    }

    public void setCreateTime(Date createTime) {
        this.createTime = createTime;
    }

    public Date getReadTime() {
        return readTime;
    }

    public void setReadTime(Date readTime) {
        this.readTime = readTime;
    }

    @Override
    public String toString() {
        return "ReadRecord{procInstId=" + procInstId + ", nodeId=" + nodeId + ", receiver=" + receiver
                + ", readFlag=" + readFlag + "}";
    }
}
