package com.cxt.vo;

/**
 * 新版设计器部署结果（POST /api/designer/models/{id}/deploy）。
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public class DesignerDeployVo {

    /** 部署 id */
    private String deploymentId;

    /** 流程定义 id */
    private String processDefinitionId;

    /** 流程定义 key */
    private String processDefinitionKey;

    /** 流程定义版本号 */
    private Integer version;

    public String getDeploymentId() {
        return deploymentId;
    }

    public void setDeploymentId(String deploymentId) {
        this.deploymentId = deploymentId;
    }

    public String getProcessDefinitionId() {
        return processDefinitionId;
    }

    public void setProcessDefinitionId(String processDefinitionId) {
        this.processDefinitionId = processDefinitionId;
    }

    public String getProcessDefinitionKey() {
        return processDefinitionKey;
    }

    public void setProcessDefinitionKey(String processDefinitionKey) {
        this.processDefinitionKey = processDefinitionKey;
    }

    public Integer getVersion() {
        return version;
    }

    public void setVersion(Integer version) {
        this.version = version;
    }
}