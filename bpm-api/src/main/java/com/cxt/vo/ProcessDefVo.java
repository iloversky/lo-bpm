package com.cxt.vo;

/**
 * 已部署流程定义（可发起流程）选项，对应 GET /api/process-defs。
 *
 * <p>前端「启动流程」下拉直接使用 {@code key} 作为 startProc 的 procDefId 入参
 * （存量 startProc 内部按流程 key 启动），不依赖解析 defId。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public class ProcessDefVo {

    /** 流程定义 key（启动流程入参） */
    private String key;

    /** 流程定义名称 */
    private String name;

    /** 版本号 */
    private Integer version;

    /** 流程定义 ID（key:version:deploymentId） */
    private String defId;

    /** 关联模型 ID，可为空 */
    private String modelId;

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Integer getVersion() {
        return version;
    }

    public void setVersion(Integer version) {
        this.version = version;
    }

    public String getDefId() {
        return defId;
    }

    public void setDefId(String defId) {
        this.defId = defId;
    }

    public String getModelId() {
        return modelId;
    }

    public void setModelId(String modelId) {
        this.modelId = modelId;
    }
}
