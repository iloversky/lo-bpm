package com.cxt.api.dto;

/**
 * 新版设计器新建模型请求体（POST /api/designer/models）。
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public class DesignerCreateRequest {

    /** 流程名称（必填，最长 200 字符） */
    private String name;

    /** 流程描述（可选，最长 1000 字符） */
    private String description;

    /** 所属系统别 id（必填，正整数，需存在于 act_system） */
    private Integer systemId;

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
}