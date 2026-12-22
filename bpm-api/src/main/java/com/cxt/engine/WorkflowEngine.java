package com.cxt.engine;

import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * Q-17 流程引擎适配层（Flowable 7.2）。
 *
 * <p>面向业务服务与后续 Q-27~Q-30 流程运维，统一封装部署、启动、任务生命周期、
 * 评论、查询、状态跳转与实例终止等引擎操作，屏蔽 Flowable 具体 API 细节。
 * 引擎切换或升级时只需替换实现类。</p>
 */
public interface WorkflowEngine {

    DeploymentInfo deploy(String name, String resourceName, String bpmnXml);

    DeploymentInfo deployModel(String name, String resourceName, byte[] bpmnXmlBytes);

    void deleteDeployment(String deploymentId, boolean cascade);

    List<ProcessDefinitionInfo> listLatestProcessDefinitionsByKey(String key);

    /** 列出所有流程定义的最新版本（Q-30 按节点启动的流程选择）。 */
    List<ProcessDefinitionInfo> listLatestProcessDefinitions();

    ProcessDefinitionInfo getLatestProcessDefinitionByKey(String key);

    /**
     * 列出流程定义中的用户任务节点（Q-30 管理员任意节点启动/跳转候选节点）。
     */
    List<UserTaskDefinition> listUserTaskDefinitions(String processDefinitionId);

    ProcessInstanceInfo startProcessByKey(String processDefinitionKey, String businessKey, Map<String, Object> variables);

    ProcessInstanceInfo startProcessById(String processDefinitionId, String businessKey, Map<String, Object> variables);

    /**
     * Q-30 从指定用户任务节点启动流程实例（启动后自动推进并停留在目标节点）。
     */
    ProcessInstanceInfo startProcessAtActivity(String processDefinitionId, String targetActivityId,
                                               String businessKey, Map<String, Object> variables);

    ProcessInstanceInfo getProcessInstance(String processInstanceId);

    boolean isProcessInstanceActive(String processInstanceId);

    List<String> getActiveActivityIds(String processInstanceId);

    ProcessInstanceInfo terminateProcessInstance(String processInstanceId, String reason);

    void changeActivityState(String processInstanceId, String currentActivityId, String targetActivityId,
                             Map<String, Object> variables);

    /**
     * Q-30 将流程实例当前所有活动节点（含并行分支/多实例）折叠跳转到目标活动节点。
     */
    void moveActiveActivitiesTo(String processInstanceId, String targetActivityId,
                                Map<String, Object> variables);

    List<TaskInfo> listActiveTasks(String processInstanceId);

    TaskInfo getTask(String taskId);

    void completeTask(String taskId, Map<String, Object> variables);

    void claimTask(String taskId, String userId);

    void unclaimTask(String taskId);

    void setTaskAssignee(String taskId, String userId);

    void addCandidateUser(String taskId, String userId);

    void addCandidateGroup(String taskId, String groupId);

    void delegateTask(String taskId, String userId);

    void resolveTask(String taskId, Map<String, Object> variables);

    void deleteTask(String taskId, String deleteReason);

    void setTaskVariables(String taskId, Map<String, Object> variables);

    void addComment(String taskId, String processInstanceId, String message);

    List<CommentInfo> listProcessInstanceComments(String processInstanceId);

    List<HistoricTaskInfo> listHistoricTaskInstances(String processInstanceId);

    HistoricTaskInfo getHistoricTaskInstance(String taskId);

    List<HistoricActivityInfo> listHistoricActivities(String processInstanceId);

    Map<String, Object> getProcessVariables(String processInstanceId);

    Object getProcessVariable(String processInstanceId, String variableName);

    void setProcessVariable(String processInstanceId, String name, Object value);

    record DeploymentInfo(String deploymentId, String processDefinitionId, String processDefinitionKey, int version) {
    }

    record ProcessDefinitionInfo(String id, String deploymentId, String key, String name, int version) {
    }

    record UserTaskDefinition(String id, String name, boolean multiInstance) {
    }

    record ProcessInstanceInfo(String id, String processDefinitionId, String processDefinitionKey,
                               String businessKey, String name, boolean ended, boolean suspended,
                               Date startTime, Date endTime, String deleteReason) {
    }

    record TaskInfo(String id, String name, String taskDefinitionKey, String processInstanceId,
                    String processDefinitionId, String assignee, String owner,
                    List<String> candidateUsers, List<String> candidateGroups) {
    }

    record CommentInfo(String id, String type, String userId, String message, Date time, String taskId,
                       String processInstanceId) {
    }

    record HistoricTaskInfo(String id, String name, String taskDefinitionKey, String processInstanceId,
                            String assignee, String deleteReason, Date startTime, Date endTime) {
    }

    record HistoricActivityInfo(String activityId, String activityName, String activityType,
                                String assignee, Date startTime, Date endTime) {
    }
}