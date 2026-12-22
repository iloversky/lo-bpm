package com.cxt.api.definition;

import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.repository.DeploymentBuilder;
import org.flowable.engine.repository.ProcessDefinition;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * B-06 基于 Flowable 7.2 的流程定义治理网关实现。
 */
@Component
public class FlowableBpmDefinitionEngine implements BpmDefinitionEngine {
    @Resource
    private RepositoryService repositoryService;
    @Resource
    private RuntimeService runtimeService;

    @Override
    public Map<String, Object> deploy(String systemCode, String processKey, String processName, String bpmnXml) {
        DeploymentBuilder builder = repositoryService.createDeployment()
                .name(processName)
                .category(systemCode)
                .addString("process.bpmn20.xml", bpmnXml);
        String deploymentId = builder.deploy().getId();
        ProcessDefinition def = repositoryService.createProcessDefinitionQuery()
                .deploymentId(deploymentId).singleResult();
        if (def == null) {
            repositoryService.deleteDeployment(deploymentId, true);
            throw new IllegalArgumentException("BPMN 部署后未找到流程定义");
        }
        if (processKey != null && !processKey.equals(def.getKey())) {
            repositoryService.deleteDeployment(deploymentId, true);
            throw new IllegalArgumentException("processKey 与 BPMN 中流程 id 不一致: " + def.getKey());
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("definitionId", def.getId());
        out.put("deploymentId", deploymentId);
        out.put("version", def.getVersion());
        out.put("processKey", def.getKey());
        return out;
    }

    @Override
    public void offline(String definitionId) {
        ProcessDefinition def = repositoryService.createProcessDefinitionQuery()
                .processDefinitionId(definitionId).singleResult();
        if (def != null && !def.isSuspended()) {
            // 不挂起在途实例，仅禁止该定义发起新实例
            repositoryService.suspendProcessDefinitionById(definitionId, false, null);
        }
    }

    @Override
    public void delete(String definitionId) {
        ProcessDefinition def = repositoryService.createProcessDefinitionQuery()
                .processDefinitionId(definitionId).singleResult();
        if (def != null) {
            repositoryService.deleteDeployment(def.getDeploymentId(), true);
        }
    }

    @Override
    public long countRunningInstances(String definitionId) {
        return runtimeService.createProcessInstanceQuery().processDefinitionId(definitionId).count();
    }
}