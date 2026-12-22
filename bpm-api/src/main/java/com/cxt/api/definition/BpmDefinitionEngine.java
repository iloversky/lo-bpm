package com.cxt.api.definition;

import java.util.Map;

/**
 * B-06 流程定义治理引擎网关：隔离 Flowable 7 部署、挂起、删除、运行实例统计 API。
 */
public interface BpmDefinitionEngine {
    /**
     * 部署 BPMN XML，返回引擎流程定义信息：definitionId / deploymentId / version。
     */
    Map<String, Object> deploy(String systemCode, String processKey, String processName, String bpmnXml);

    /** 下线（挂起流程定义，不影响已在途实例继续流转）。 */
    void offline(String definitionId);

    /** 物理删除流程定义及其部署（调用前由业务层保证无运行实例）。 */
    void delete(String definitionId);

    /** 运行中流程实例数量。 */
    long countRunningInstances(String definitionId);
}