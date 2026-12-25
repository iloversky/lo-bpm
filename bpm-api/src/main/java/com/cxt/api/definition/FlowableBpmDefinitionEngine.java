package com.cxt.api.definition;

import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.repository.DeploymentBuilder;
import org.flowable.engine.repository.ProcessDefinition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * B-06 基于 Flowable 7.2 的流程定义治理网关实现。
 */
@Component
public class FlowableBpmDefinitionEngine implements BpmDefinitionEngine {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlowableBpmDefinitionEngine.class);

    @Resource
    private RepositoryService repositoryService;
    @Resource
    private RuntimeService runtimeService;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    /** 写入流程定义治理元数据（bpm_process_definition_meta），旧版本置为 SUPERSEDED。 */
    private void writeMeta(String systemCode, ProcessDefinition def) {
        if (jdbcTemplate == null) {
            return;
        }
        try {
            jdbcTemplate.update("UPDATE bpm_process_definition_meta SET status = 'SUPERSEDED', updated_at = NOW() "
                    + "WHERE system_code = ? AND process_key = ? AND status = 'ACTIVE'", systemCode, def.getKey());
            jdbcTemplate.update("INSERT INTO bpm_process_definition_meta "
                            + "(id, system_code, process_key, process_name, definition_id, deployment_id, version, status, created_by, created_at, updated_at) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, NOW(), NOW())",
                    java.util.UUID.randomUUID().toString(), systemCode, def.getKey(), def.getName(),
                    def.getId(), def.getDeploymentId(), def.getVersion(), "deploy-api");
        } catch (Exception e) {
            LOGGER.warn("写入流程定义治理元数据失败 defId={}：{}", def.getId(), e.getMessage());
        }
    }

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
        // 系统别同步写入流程定义分类与治理元数据，运行时按流程定义即可取到业务系统
        if (systemCode != null && !systemCode.trim().isEmpty()) {
            try {
                repositoryService.setProcessDefinitionCategory(def.getId(), systemCode.trim());
            } catch (Exception e) {
                LOGGER.warn("写入流程定义分类失败 defId={}：{}", def.getId(), e.getMessage());
            }
            writeMeta(systemCode.trim(), def);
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