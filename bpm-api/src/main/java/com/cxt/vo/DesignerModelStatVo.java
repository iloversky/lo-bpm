package com.cxt.vo;

/**
 * 新版设计器模型状态 VO（GET /api/designer/models/{id}/stat）。
 *
 * <p>前端用它在列表页决定"编辑/部署/下线/删除"是否可点，避免逐个点开才报错。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-24
 */
public class DesignerModelStatVo {

    /** 模型 id */
    private Integer modelId;

    /** 是否已部署 */
    private Boolean deployed;

    /** 运行中的任务数（用于判断能否下线） */
    private Integer runningTaskCount;

    /** 是否可编辑（未部署才可编辑） */
    private Boolean editable;

    /** 是否可下线（已部署且无运行中任务） */
    private Boolean offlineable;

    /** 是否可删除（未部署才可删除） */
    private Boolean deletable;

    public Integer getModelId() {
        return modelId;
    }

    public void setModelId(Integer modelId) {
        this.modelId = modelId;
    }

    public Boolean getDeployed() {
        return deployed;
    }

    public void setDeployed(Boolean deployed) {
        this.deployed = deployed;
    }

    public Integer getRunningTaskCount() {
        return runningTaskCount;
    }

    public void setRunningTaskCount(Integer runningTaskCount) {
        this.runningTaskCount = runningTaskCount;
    }

    public Boolean getEditable() {
        return editable;
    }

    public void setEditable(Boolean editable) {
        this.editable = editable;
    }

    public Boolean getOfflineable() {
        return offlineable;
    }

    public void setOfflineable(Boolean offlineable) {
        this.offlineable = offlineable;
    }

    public Boolean getDeletable() {
        return deletable;
    }

    public void setDeletable(Boolean deletable) {
        this.deletable = deletable;
    }
}