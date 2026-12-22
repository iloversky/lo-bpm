package com.cxt.vo;

/**
 * 新版设计器模型读取结果（GET /api/designer/models/{id}/xml）。
 *
 * <p>xml 为 BPMN 2.0 XML 唯一真源；其余字段供编辑器工具栏与保存回写使用。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public class DesignerModelVo {

    /** 模型 id（ACT_RE_MODEL.ID_） */
    private Integer modelId;

    /** 流程名称 */
    private String name;

    /** 流程描述 */
    private String description;

    /** 所属系统别 id */
    private Integer systemId;

    /** 模型格式标识：新版固定为 bpmn2 */
    private String category;

    /** 是否已部署 */
    private Boolean deployed;

    /** BPMN 2.0 XML 文本 */
    private String xml;

    public Integer getModelId() {
        return modelId;
    }

    public void setModelId(Integer modelId) {
        this.modelId = modelId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getSystemId() {
        return systemId;
    }

    public void setSystemId(Integer systemId) {
        this.systemId = systemId;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public Boolean getDeployed() {
        return deployed;
    }

    public void setDeployed(Boolean deployed) {
        this.deployed = deployed;
    }

    public String getXml() {
        return xml;
    }

    public void setXml(String xml) {
        this.xml = xml;
    }
}