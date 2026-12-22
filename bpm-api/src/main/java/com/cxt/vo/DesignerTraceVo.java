package com.cxt.vo;

/**
 * 新版设计器追踪态返回结构（GET /api/designer/trace/{procInstId}）。
 *
 * <p>追踪态只读：返回该实例所用流程定义版本的 BPMN XML、审批意见与当前活动节点集合，
 * 由前端画布叠加高亮与气泡（P3 D-19/D-20 完善交互）。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public class DesignerTraceVo {

    /** 流程实例 id */
    private String procInstId;

    /** 流程定义 id（含版本） */
    private String procDefId;

    /** 流程定义 key */
    private String procDefKey;

    /** 流程定义名称 */
    private String procDefName;

    /** 流程实例所属模型 id（能按部署匹配到 ACT_RE_MODEL 时返回，否则为空） */
    private Integer modelId;

    /** 实例所用流程定义版本的 BPMN 2.0 XML */
    private String xml;

    /**
     * 审批意见 / 流程评论列表。
     *
     * <p>JavaBean 使用 {@code List<DesignerCommentVo>}，此处不放复杂泛型描述以保持简洁。</p>
     */
    private java.util.List<DesignerCommentVo> comments;

    /** 当前活动节点（ACT_RU_TASK.TASK_DEF_KEY_ 去重列表，实例已结束时为空） */
    private java.util.List<String> activeNodeIds;

    /** 历史已流转节点（ACT_HI_ACTINST.ACT_ID_ 去重列表，不含顺序流，用于历史节点着色） */
    private java.util.List<String> historyNodeIds;

    public String getProcInstId() {
        return procInstId;
    }

    public void setProcInstId(String procInstId) {
        this.procInstId = procInstId;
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

    public String getProcDefName() {
        return procDefName;
    }

    public void setProcDefName(String procDefName) {
        this.procDefName = procDefName;
    }

    public Integer getModelId() {
        return modelId;
    }

    public void setModelId(Integer modelId) {
        this.modelId = modelId;
    }

    public String getXml() {
        return xml;
    }

    public void setXml(String xml) {
        this.xml = xml;
    }

    public java.util.List<DesignerCommentVo> getComments() {
        return comments;
    }

    public void setComments(java.util.List<DesignerCommentVo> comments) {
        this.comments = comments;
    }

    public java.util.List<String> getActiveNodeIds() {
        return activeNodeIds;
    }

    public void setActiveNodeIds(java.util.List<String> activeNodeIds) {
        this.activeNodeIds = activeNodeIds;
    }

    public java.util.List<String> getHistoryNodeIds() {
        return historyNodeIds;
    }

    public void setHistoryNodeIds(java.util.List<String> historyNodeIds) {
        this.historyNodeIds = historyNodeIds;
    }
}