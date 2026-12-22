package com.cxt.api.dto;

/**
 * 新版设计器导入 BPMN 请求（Q-01）。
 */
public class DesignerImportRequest {
    private String name;
    private String description;
    private Integer systemId;
    private String fileName;
    private String xml;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Integer getSystemId() { return systemId; }
    public void setSystemId(Integer systemId) { this.systemId = systemId; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public String getXml() { return xml; }
    public void setXml(String xml) { this.xml = xml; }
}
