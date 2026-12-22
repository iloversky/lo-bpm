package com.cxt.api.dto;

/**
 * 新版设计器保存模型请求体（PUT /api/designer/models/{id}/xml）。
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public class DesignerSaveRequest {

    /** 流程名称（必填，最长 200 字符） */
    private String name;

    /** 流程描述（可选，最长 1000 字符） */
    private String description;

    /** BPMN 2.0 XML（必填，UTF-8 文本，最大 2MB） */
    private String xml;

    /** 画布导出的 SVG（可选，用于后端 Batik 生成列表缩略图 PNG，最大 2MB） */
    private String svg;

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

    public String getXml() {
        return xml;
    }

    public void setXml(String xml) {
        this.xml = xml;
    }

    public String getSvg() {
        return svg;
    }

    public void setSvg(String svg) {
        this.svg = svg;
    }
}