package com.cxt.api.dto;

import com.cxt.api.common.PageParam;

/**
 * 流程定义列表查询参数，对应 GET /api/models。
 *
 * <p>字段名与前端契约一致（systemId/modelName/deployStatus/pageNum/pageSize），
 * 分页字段继承 {@link PageParam}，复用统一的默认值与边界校验。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-15
 */
public class ModelListQuery extends PageParam {

    /** 系统 ID（可选） */
    private String systemId;

    /** 流程名称，模糊匹配（可选） */
    private String modelName;

    /** 部署状态（可选）：0=未部署，1=已部署 */
    private String deployStatus;

    public String getSystemId() {
        return systemId;
    }

    public void setSystemId(String systemId) {
        this.systemId = systemId;
    }

    public String getModelName() {
        return modelName;
    }

    public void setModelName(String modelName) {
        this.modelName = modelName;
    }

    public String getDeployStatus() {
        return deployStatus;
    }

    public void setDeployStatus(String deployStatus) {
        this.deployStatus = deployStatus;
    }
}
