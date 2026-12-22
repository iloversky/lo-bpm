package com.cxt.engine;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.Process;
import org.flowable.bpmn.model.UserTask;
import org.flowable.engine.HistoryService;
import org.flowable.engine.ProcessEngine;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.history.HistoricActivityInstance;
import org.flowable.engine.history.HistoricProcessInstance;
import org.flowable.engine.repository.Deployment;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.engine.task.Comment;
import org.flowable.identitylink.api.IdentityLink;
import org.flowable.identitylink.api.IdentityLinkType;
import org.flowable.task.api.Task;
import org.flowable.task.api.history.HistoricTaskInstance;
import org.springframework.stereotype.Service;

/**
 * Flowable 7.2 引擎适配层默认实现。
 */
@Service
public class FlowableWorkflowEngine implements WorkflowEngine {

    private final RepositoryService repositoryService;
    private final RuntimeService runtimeService;
    private final TaskService taskService;
    private final HistoryService historyService;

    public FlowableWorkflowEngine(ProcessEngine processEngine) {
        this.repositoryService = processEngine.getRepositoryService();
        this.runtimeService = processEngine.getRuntimeService();
        this.taskService = processEngine.getTaskService();
        this.historyService = processEngine.getHistoryService();
    }

    @Override
    public DeploymentInfo deploy(String name, String resourceName, String bpmnXml) {
        return deployModel(name, resourceName, bpmnXml == null ? null : bpmnXml.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public DeploymentInfo deployModel(String name, String resourceName, byte[] bpmnXmlBytes) {
        if (bpmnXmlBytes == null || bpmnXmlBytes.length == 0) {
            throw new IllegalArgumentException("BPMN XML 不能为空");
        }
        Deployment deployment = repositoryService.createDeployment()
                .name(name)
                .addBytes(resourceName, bpmnXmlBytes)
                .deploy();
        ProcessDefinition definition = repositoryService.createProcessDefinitionQuery()
                .deploymentId(deployment.getId())
                .singleResult();
        return new DeploymentInfo(deployment.getId(),
                definition == null ? null : definition.getId(),
                definition == null ? null : definition.getKey(),
                definition == null ? 0 : definition.getVersion());
    }

    @Override
    public void deleteDeployment(String deploymentId, boolean cascade) {
        repositoryService.deleteDeployment(deploymentId, cascade);
    }

    @Override
    public List<ProcessDefinitionInfo> listLatestProcessDefinitionsByKey(String key) {
        List<ProcessDefinition> definitions = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey(key)
                .latestVersion()
                .list();
        List<ProcessDefinitionInfo> result = new ArrayList<ProcessDefinitionInfo>();
        for (ProcessDefinition definition : definitions) {
            result.add(new ProcessDefinitionInfo(definition.getId(), definition.getDeploymentId(),
                    definition.getKey(), definition.getName(), definition.getVersion()));
        }
        return result;
    }

    @Override
    public List<ProcessDefinitionInfo> listLatestProcessDefinitions() {
        List<ProcessDefinition> definitions = repositoryService.createProcessDefinitionQuery()
                .latestVersion()
                .orderByProcessDefinitionKey().asc()
                .list();
        List<ProcessDefinitionInfo> result = new ArrayList<ProcessDefinitionInfo>();
        for (ProcessDefinition definition : definitions) {
            result.add(new ProcessDefinitionInfo(definition.getId(), definition.getDeploymentId(),
                    definition.getKey(), definition.getName(), definition.getVersion()));
        }
        return result;
    }

    @Override
    public ProcessDefinitionInfo getLatestProcessDefinitionByKey(String key) {
        ProcessDefinition definition = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey(key)
                .latestVersion()
                .singleResult();
        if (definition == null) {
            return null;
        }
        return new ProcessDefinitionInfo(definition.getId(), definition.getDeploymentId(),
                definition.getKey(), definition.getName(), definition.getVersion());
    }

    @Override
    public List<UserTaskDefinition> listUserTaskDefinitions(String processDefinitionId) {
        BpmnModel model = repositoryService.getBpmnModel(processDefinitionId);
        List<UserTaskDefinition> result = new ArrayList<UserTaskDefinition>();
        if (model == null) {
            return result;
        }
        for (Process process : model.getProcesses()) {
            List<UserTask> userTasks = process.findFlowElementsOfType(UserTask.class, true);
            if (userTasks == null) {
                continue;
            }
            for (UserTask userTask : userTasks) {
                if (userTask.getId() == null || userTask.getId().trim().isEmpty()) {
                    continue;
                }
                result.add(new UserTaskDefinition(userTask.getId(), userTask.getName(),
                        userTask.getLoopCharacteristics() != null));
            }
        }
        return result;
    }

    @Override
    public ProcessInstanceInfo startProcessByKey(String processDefinitionKey, String businessKey,
                                                 Map<String, Object> variables) {
        ProcessInstance instance = runtimeService.startProcessInstanceByKey(processDefinitionKey, businessKey,
                safeVariables(variables));
        return toProcessInfo(instance);
    }

    @Override
    public ProcessInstanceInfo startProcessById(String processDefinitionId, String businessKey,
                                                Map<String, Object> variables) {
        ProcessInstance instance = runtimeService.startProcessInstanceById(processDefinitionId, businessKey,
                safeVariables(variables));
        return toProcessInfo(instance);
    }

    @Override
    public ProcessInstanceInfo startProcessAtActivity(String processDefinitionId, String targetActivityId,
                                                      String businessKey, Map<String, Object> variables) {
        ProcessInstanceInfo started = startProcessById(processDefinitionId, businessKey, variables);
        List<String> activeIds = getActiveActivityIds(started.id());
        if (activeIds.isEmpty()) {
            throw new IllegalStateException("流程启动后已直接结束，无法停留在目标节点：" + targetActivityId);
        }
        if (activeIds.size() > 1 && activeIds.contains(targetActivityId)) {
            // 并行分支节点无法单独启动：启动会同时产生其他分支任务，必须收敛，避免留下孤立并行实例
            try {
                runtimeService.deleteProcessInstance(started.id(), "并行分支节点不支持单独按节点启动");
            } catch (Exception ignored) {
                // 清理失败不掩盖原始错误
            }
            throw new IllegalStateException("目标节点位于并行分支中，无法单独按节点启动，请选择汇聚后的节点或普通节点");
        }
        if (!activeIds.contains(targetActivityId)) {
            moveActiveActivitiesTo(started.id(), targetActivityId, null);
        }
        return getProcessInstance(started.id());
    }

    @Override
    public ProcessInstanceInfo getProcessInstance(String processInstanceId) {
        ProcessInstance active = runtimeService.createProcessInstanceQuery()
                .processInstanceId(processInstanceId)
                .singleResult();
        if (active != null) {
            return toProcessInfo(active);
        }
        HistoricProcessInstance historic = historyService.createHistoricProcessInstanceQuery()
                .processInstanceId(processInstanceId)
                .singleResult();
        if (historic == null) {
            return null;
        }
        return new ProcessInstanceInfo(historic.getId(), historic.getProcessDefinitionId(),
                historic.getProcessDefinitionKey(), historic.getBusinessKey(), historic.getName(),
                historic.getEndTime() != null, false, historic.getStartTime(), historic.getEndTime(),
                historic.getDeleteReason());
    }

    @Override
    public boolean isProcessInstanceActive(String processInstanceId) {
        return runtimeService.createProcessInstanceQuery()
                .processInstanceId(processInstanceId)
                .count() > 0;
    }

    @Override
    public List<String> getActiveActivityIds(String processInstanceId) {
        List<String> ids = runtimeService.getActiveActivityIds(processInstanceId);
        return ids == null ? Collections.<String>emptyList() : ids;
    }

    @Override
    public ProcessInstanceInfo terminateProcessInstance(String processInstanceId, String reason) {
        ProcessInstanceInfo before = getProcessInstance(processInstanceId);
        if (before == null) {
            throw new IllegalArgumentException("流程实例不存在：" + processInstanceId);
        }
        if (before.ended()) {
            return before;
        }
        runtimeService.deleteProcessInstance(processInstanceId, reason);
        return getProcessInstance(processInstanceId);
    }

    @Override
    public void changeActivityState(String processInstanceId, String currentActivityId, String targetActivityId,
                                    Map<String, Object> variables) {
        runtimeService.createChangeActivityStateBuilder()
                .processInstanceId(processInstanceId)
                .moveActivityIdTo(currentActivityId, targetActivityId)
                .processVariables(safeVariables(variables))
                .changeState();
    }

    @Override
    public void moveActiveActivitiesTo(String processInstanceId, String targetActivityId,
                                       Map<String, Object> variables) {
        List<String> activeIds = new ArrayList<String>(new java.util.LinkedHashSet<String>(
                getActiveActivityIds(processInstanceId)));
        if (activeIds.isEmpty()) {
            throw new IllegalStateException("流程实例当前没有活动节点，无法跳转：" + processInstanceId);
        }
        if (activeIds.size() == 1 && targetActivityId.equals(activeIds.get(0))) {
            return;
        }
        org.flowable.engine.runtime.ChangeActivityStateBuilder builder = runtimeService
                .createChangeActivityStateBuilder()
                .processInstanceId(processInstanceId);
        if (activeIds.size() == 1) {
            builder.moveActivityIdTo(activeIds.get(0), targetActivityId);
        } else {
            builder.moveActivityIdsToSingleActivityId(activeIds, targetActivityId);
        }
        builder.processVariables(safeVariables(variables)).changeState();
    }

    @Override
    public List<TaskInfo> listActiveTasks(String processInstanceId) {
        List<Task> tasks = taskService.createTaskQuery()
                .processInstanceId(processInstanceId)
                .orderByTaskCreateTime().asc()
                .list();
        List<TaskInfo> result = new ArrayList<TaskInfo>();
        for (Task task : tasks) {
            result.add(toTaskInfo(task));
        }
        return result;
    }

    @Override
    public TaskInfo getTask(String taskId) {
        Task task = taskService.createTaskQuery().taskId(taskId).singleResult();
        return task == null ? null : toTaskInfo(task);
    }

    @Override
    public void completeTask(String taskId, Map<String, Object> variables) {
        taskService.complete(taskId, safeVariables(variables));
    }

    @Override
    public void claimTask(String taskId, String userId) {
        taskService.claim(taskId, userId);
    }

    @Override
    public void unclaimTask(String taskId) {
        taskService.unclaim(taskId);
    }

    @Override
    public void setTaskAssignee(String taskId, String userId) {
        taskService.setAssignee(taskId, userId);
    }

    @Override
    public void addCandidateUser(String taskId, String userId) {
        taskService.addCandidateUser(taskId, userId);
    }

    @Override
    public void addCandidateGroup(String taskId, String groupId) {
        taskService.addCandidateGroup(taskId, groupId);
    }

    @Override
    public void delegateTask(String taskId, String userId) {
        taskService.delegateTask(taskId, userId);
    }

    @Override
    public void resolveTask(String taskId, Map<String, Object> variables) {
        taskService.resolveTask(taskId, safeVariables(variables));
    }

    @Override
    public void deleteTask(String taskId, String deleteReason) {
        taskService.deleteTask(taskId, deleteReason);
    }

    @Override
    public void setTaskVariables(String taskId, Map<String, Object> variables) {
        taskService.setVariables(taskId, safeVariables(variables));
    }

    @Override
    public void addComment(String taskId, String processInstanceId, String message) {
        taskService.addComment(taskId, processInstanceId, message == null ? "" : message);
    }

    @Override
    public List<CommentInfo> listProcessInstanceComments(String processInstanceId) {
        List<Comment> comments = taskService.getProcessInstanceComments(processInstanceId);
        List<CommentInfo> result = new ArrayList<CommentInfo>();
        if (comments != null) {
            for (Comment comment : comments) {
                result.add(new CommentInfo(comment.getId(), comment.getType(), comment.getUserId(),
                        comment.getFullMessage(), comment.getTime(), comment.getTaskId(),
                        comment.getProcessInstanceId()));
            }
        }
        return result;
    }

    @Override
    public List<HistoricTaskInfo> listHistoricTaskInstances(String processInstanceId) {
        List<HistoricTaskInstance> tasks = historyService.createHistoricTaskInstanceQuery()
                .processInstanceId(processInstanceId)
                .orderByHistoricTaskInstanceStartTime().asc()
                .list();
        List<HistoricTaskInfo> result = new ArrayList<HistoricTaskInfo>();
        for (HistoricTaskInstance task : tasks) {
            result.add(toHistoricTaskInfo(task));
        }
        return result;
    }

    @Override
    public HistoricTaskInfo getHistoricTaskInstance(String taskId) {
        HistoricTaskInstance task = historyService.createHistoricTaskInstanceQuery()
                .taskId(taskId)
                .singleResult();
        return task == null ? null : toHistoricTaskInfo(task);
    }

    @Override
    public List<HistoricActivityInfo> listHistoricActivities(String processInstanceId) {
        List<HistoricActivityInstance> activities = historyService.createHistoricActivityInstanceQuery()
                .processInstanceId(processInstanceId)
                .orderByHistoricActivityInstanceStartTime().asc()
                .list();
        List<HistoricActivityInfo> result = new ArrayList<HistoricActivityInfo>();
        for (HistoricActivityInstance activity : activities) {
            result.add(new HistoricActivityInfo(activity.getActivityId(), activity.getActivityName(),
                    activity.getActivityType(), activity.getAssignee(), activity.getStartTime(),
                    activity.getEndTime()));
        }
        return result;
    }

    @Override
    public Map<String, Object> getProcessVariables(String processInstanceId) {
        Map<String, Object> variables = runtimeService.getVariables(processInstanceId);
        return variables == null ? new LinkedHashMap<String, Object>() : variables;
    }

    @Override
    public Object getProcessVariable(String processInstanceId, String variableName) {
        return runtimeService.getVariable(processInstanceId, variableName);
    }

    @Override
    public void setProcessVariable(String processInstanceId, String name, Object value) {
        runtimeService.setVariable(processInstanceId, name, value);
    }

    private ProcessInstanceInfo toProcessInfo(ProcessInstance instance) {
        return new ProcessInstanceInfo(instance.getId(), instance.getProcessDefinitionId(),
                instance.getProcessDefinitionKey(), instance.getBusinessKey(), instance.getName(),
                false, instance.isSuspended(), instance.getStartTime(), null, null);
    }

    private TaskInfo toTaskInfo(Task task) {
        List<String> candidateUsers = new ArrayList<String>();
        List<String> candidateGroups = new ArrayList<String>();
        List<IdentityLink> links = taskService.getIdentityLinksForTask(task.getId());
        if (links != null) {
            for (IdentityLink link : links) {
                if (IdentityLinkType.CANDIDATE.equals(link.getType())) {
                    if (link.getUserId() != null) {
                        candidateUsers.add(link.getUserId());
                    }
                    if (link.getGroupId() != null) {
                        candidateGroups.add(link.getGroupId());
                    }
                }
            }
        }
        return new TaskInfo(task.getId(), task.getName(), task.getTaskDefinitionKey(),
                task.getProcessInstanceId(), task.getProcessDefinitionId(), task.getAssignee(),
                task.getOwner(), candidateUsers, candidateGroups);
    }

    private HistoricTaskInfo toHistoricTaskInfo(HistoricTaskInstance task) {
        return new HistoricTaskInfo(task.getId(), task.getName(), task.getTaskDefinitionKey(),
                task.getProcessInstanceId(), task.getAssignee(), task.getDeleteReason(),
                task.getStartTime(), task.getEndTime());
    }

    private Map<String, Object> safeVariables(Map<String, Object> variables) {
        return variables == null ? new LinkedHashMap<String, Object>() : variables;
    }
}