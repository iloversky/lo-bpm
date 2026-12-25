package com.cxt.api.ops;

import com.cxt.dao.mapper.ProcOpsAuditMapper;
import com.cxt.engine.WorkflowEngine;
import com.cxt.engine.WorkflowEngine.ProcessDefinitionInfo;
import com.cxt.engine.WorkflowEngine.ProcessInstanceInfo;
import com.cxt.engine.WorkflowEngine.TaskInfo;
import com.cxt.engine.WorkflowEngine.UserTaskDefinition;
import com.cxt.entity.BpmProcOpsAudit;
import com.cxt.identity.IdentityRouter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 四期 Q-27~Q-30：管理员流程运维服务（终止、改派、节点跳转、按节点启动、审计）。
 *
 * <p>所有变更操作必须填写原因、校验目标办理人有效性，并无论成功失败都写入
 * {@code bpm_proc_ops_audit} 审计表。</p>
 */
@Service
public class BpmProcOpsService {

    private static final Logger log = LoggerFactory.getLogger(BpmProcOpsService.class);

    public static final String ACTION_TERMINATE = "TERMINATE";
    public static final String ACTION_REASSIGN = "REASSIGN";
    public static final String ACTION_JUMP = "JUMP";
    public static final String ACTION_START_AT = "START_AT";

    private final WorkflowEngine workflowEngine;
    private final ProcOpsAuditMapper auditMapper;
    private final IdentityRouter identityRouter;

    /** 改派/跳转后同步办理人（回填超时记录、补发待办事件），未启用时为空。 */
    private ObjectProvider<com.cxt.api.event.BpmTaskAssignmentSync> taskAssignmentSyncProvider;

    @Autowired(required = false)
    public void setTaskAssignmentSyncProvider(
            ObjectProvider<com.cxt.api.event.BpmTaskAssignmentSync> provider) {
        this.taskAssignmentSyncProvider = provider;
    }

    private void syncAssigned(String taskId) {
        if (taskAssignmentSyncProvider == null || taskId == null || taskId.trim().isEmpty()) {
            return;
        }
        try {
            com.cxt.api.event.BpmTaskAssignmentSync sync = taskAssignmentSyncProvider.getIfAvailable();
            if (sync != null) {
                sync.afterAssigned(taskId);
            }
        } catch (Exception e) {
            log.warn("办理人同步失败（不影响主流程）：taskId={}，err={}", taskId, e.getMessage());
        }
    }

    public BpmProcOpsService(WorkflowEngine workflowEngine, ProcOpsAuditMapper auditMapper,
                             IdentityRouter identityRouter) {
        this.workflowEngine = workflowEngine;
        this.auditMapper = auditMapper;
        this.identityRouter = identityRouter;
    }

    /** 查询实例当前活动任务（含并行/多实例任务，按 taskId 精准定位）。 */
    public Map<String, Object> listActiveTasks(String procInstId) {
        ProcessInstanceInfo instance = workflowEngine.getProcessInstance(procInstId);
        if (instance == null) {
            throw new IllegalArgumentException("流程实例不存在：" + procInstId);
        }
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("instance", instance);
        result.put("tasks", workflowEngine.listActiveTasks(procInstId));
        return result;
    }

    /** 列出所有已部署流程定义的最新版本（按节点启动下拉数据源）。 */
    public List<ProcessDefinitionInfo> listDefinitions() {
        List<ProcessDefinitionInfo> definitions = workflowEngine.listLatestProcessDefinitions();
        return definitions == null ? new ArrayList<ProcessDefinitionInfo>() : definitions;
    }

    /** 查询运行中实例所属流程定义版本中的用户任务节点（节点跳转候选）。 */
    public Map<String, Object> listInstanceUserTasks(String procInstId) {
        ProcessInstanceInfo instance = workflowEngine.getProcessInstance(procInstId);
        if (instance == null) {
            throw new IllegalArgumentException("流程实例不存在：" + procInstId);
        }
        List<UserTaskDefinition> nodes = workflowEngine.listUserTaskDefinitions(instance.processDefinitionId());
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("instanceId", instance.id());
        result.put("processDefinitionId", instance.processDefinitionId());
        result.put("userTasks", nodes == null ? new ArrayList<UserTaskDefinition>() : nodes);
        return result;
    }

    /** 查询流程定义最新版本中的用户任务节点，作为跳转/按节点启动候选。 */
    public Map<String, Object> listUserTasks(String procDefKey) {
        ProcessDefinitionInfo definition = requireDefinition(procDefKey);
        List<UserTaskDefinition> nodes = workflowEngine.listUserTaskDefinitions(definition.id());
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("definition", definition);
        result.put("userTasks", nodes);
        return result;
    }

    /** Q-28：管理员终止流程实例，必须填写原因。 */
    public Map<String, Object> terminate(String procInstId, String operator, String clientIp, String reason) {
        String procDefId = null;
        try {
            requireOperator(operator);
            String checkedReason = requireReason(reason);
            ProcessInstanceInfo instance = workflowEngine.getProcessInstance(procInstId);
            if (instance == null) {
                throw new IllegalArgumentException("流程实例不存在：" + procInstId);
            }
            procDefId = instance.processDefinitionId();
            if (instance.ended() || !workflowEngine.isProcessInstanceActive(procInstId)) {
                throw new IllegalStateException("流程实例已结束，无需终止：" + procInstId);
            }
            ProcessInstanceInfo after = workflowEngine.terminateProcessInstance(procInstId, checkedReason);
            writeAudit(operator, procInstId, procDefId, null, ACTION_TERMINATE, null, checkedReason,
                    "SUCCESS", null, clientIp);
            Map<String, Object> result = new LinkedHashMap<String, Object>();
            result.put("procInstId", procInstId);
            result.put("ended", after == null || after.ended());
            result.put("deleteReason", checkedReason);
            return result;
        } catch (RuntimeException e) {
            writeAudit(operator, procInstId, procDefId, null, ACTION_TERMINATE, null, safeReason(reason),
                    "FAIL", errorMessage(e), clientIp);
            throw e;
        }
    }

    /** Q-29：管理员改派活动任务办理人，目标办理人必须有效。 */
    public Map<String, Object> reassign(String procInstId, String taskId, String assignee,
                                        String operator, String clientIp, String reason) {
        String procDefId = null;
        try {
            requireOperator(operator);
            String checkedReason = requireReason(reason);
            String checkedAssignee = requireValidAssignee(assignee);
            TaskInfo task = workflowEngine.getTask(taskId);
            if (task == null) {
                throw new IllegalArgumentException("任务不存在或已结束：" + taskId);
            }
            if (procInstId != null && !procInstId.trim().isEmpty()
                    && !procInstId.trim().equals(task.processInstanceId())) {
                throw new IllegalArgumentException("任务不属于指定流程实例");
            }
            procDefId = task.processDefinitionId();
            if (!workflowEngine.isProcessInstanceActive(task.processInstanceId())) {
                throw new IllegalStateException("流程实例已结束，无法改派任务");
            }
            workflowEngine.setTaskAssignee(taskId, checkedAssignee);
            syncAssigned(taskId);
            writeAudit(operator, task.processInstanceId(), procDefId, taskId, ACTION_REASSIGN,
                    checkedAssignee, checkedReason, "SUCCESS", null, clientIp);
            Map<String, Object> result = new LinkedHashMap<String, Object>();
            result.put("procInstId", task.processInstanceId());
            result.put("taskId", taskId);
            result.put("assignee", checkedAssignee);
            return result;
        } catch (RuntimeException e) {
            writeAudit(operator, procInstId, procDefId, taskId, ACTION_REASSIGN, trimToNull(assignee),
                    safeReason(reason), "FAIL", errorMessage(e), clientIp);
            throw e;
        }
    }

    /** Q-30：管理员将流程实例从当前活动节点跳转到指定用户任务节点并指定目标办理人。 */
    public Map<String, Object> jump(String procInstId, String targetActivityId, String assignee,
                                    String operator, String clientIp, String reason) {
        String procDefId = null;
        try {
            requireOperator(operator);
            String checkedReason = requireReason(reason);
            String checkedAssignee = requireValidAssignee(assignee);
            String targetId = requireText(targetActivityId, "目标节点不能为空");
            ProcessInstanceInfo instance = workflowEngine.getProcessInstance(procInstId);
            if (instance == null) {
                throw new IllegalArgumentException("流程实例不存在：" + procInstId);
            }
            procDefId = instance.processDefinitionId();
            if (instance.ended() || !workflowEngine.isProcessInstanceActive(procInstId)) {
                throw new IllegalStateException("流程实例已结束，无法跳转：" + procInstId);
            }
            requireJumpTarget(procDefId, targetId);
            workflowEngine.moveActiveActivitiesTo(procInstId, targetId, null);
            List<String> assignedTasks = assignTasksAtActivity(procInstId, targetId, checkedAssignee);
            if (assignedTasks.isEmpty()) {
                throw new IllegalStateException("跳转后未在目标节点生成待办任务（可能目标节点后直接结束）");
            }
            writeAudit(operator, procInstId, procDefId, null, ACTION_JUMP,
                    targetId + " -> " + checkedAssignee, checkedReason, "SUCCESS", null, clientIp);
            Map<String, Object> result = new LinkedHashMap<String, Object>();
            result.put("procInstId", procInstId);
            result.put("targetActivityId", targetId);
            result.put("assignee", checkedAssignee);
            result.put("taskIds", assignedTasks);
            return result;
        } catch (RuntimeException e) {
            writeAudit(operator, procInstId, procDefId, null, ACTION_JUMP,
                    trimToNull(targetActivityId), safeReason(reason), "FAIL", errorMessage(e), clientIp);
            throw e;
        }
    }

    /** Q-30：管理员从流程定义中任意用户任务节点直接启动新实例并指定办理人。 */
    public Map<String, Object> startAt(String procDefKey, String activityId, String assignee, String businessKey,
                                       String operator, String clientIp, String reason) {
        String procInstId = null;
        String procDefId = null;
        try {
            requireOperator(operator);
            String checkedReason = requireReason(reason);
            String checkedAssignee = requireValidAssignee(assignee);
            String targetId = requireText(activityId, "启动节点不能为空");
            ProcessDefinitionInfo definition = requireDefinition(procDefKey);
            procDefId = definition.id();
            requireJumpTarget(procDefId, targetId);
            ProcessInstanceInfo started = workflowEngine.startProcessAtActivity(
                    procDefId, targetId, trimToNull(businessKey), null);
            procInstId = started == null ? null : started.id();
            if (procInstId == null || !workflowEngine.isProcessInstanceActive(procInstId)) {
                throw new IllegalStateException("从指定节点启动后流程已直接结束，未生成待办任务");
            }
            List<String> assignedTasks = assignTasksAtActivity(procInstId, targetId, checkedAssignee);
            if (assignedTasks.isEmpty()) {
                throw new IllegalStateException("启动后未在目标节点生成待办任务");
            }
            writeAudit(operator, procInstId, procDefId, null, ACTION_START_AT,
                    targetId + " -> " + checkedAssignee, checkedReason, "SUCCESS", null, clientIp);
            Map<String, Object> result = new LinkedHashMap<String, Object>();
            result.put("procInstId", procInstId);
            result.put("procDefId", procDefId);
            result.put("procDefKey", definition.key());
            result.put("activityId", targetId);
            result.put("assignee", checkedAssignee);
            result.put("taskIds", assignedTasks);
            return result;
        } catch (RuntimeException e) {
            writeAudit(operator, procInstId, procDefId, null, ACTION_START_AT,
                    trimJoin(trimToNull(procDefKey), trimToNull(activityId)), safeReason(reason),
                    "FAIL", errorMessage(e), clientIp);
            throw e;
        }
    }

    /** 审计日志查询（按实例、动作过滤，默认最近 50 条）。 */
    public List<BpmProcOpsAudit> listAudit(String procInstId, String action, int limit) {
        int safeLimit = limit <= 0 ? 50 : Math.min(limit, 200);
        return auditMapper.query(trimToNull(procInstId), trimToNull(action), safeLimit, 0);
    }

    private ProcessDefinitionInfo requireDefinition(String procDefKey) {
        String key = requireText(procDefKey, "流程定义标识不能为空");
        ProcessDefinitionInfo definition = workflowEngine.getLatestProcessDefinitionByKey(key);
        if (definition == null) {
            throw new IllegalArgumentException("流程定义不存在或未部署：" + key);
        }
        return definition;
    }

    private void requireJumpTarget(String procDefId, String targetActivityId) {
        List<UserTaskDefinition> nodes = workflowEngine.listUserTaskDefinitions(procDefId);
        UserTaskDefinition target = null;
        if (nodes != null) {
            for (UserTaskDefinition node : nodes) {
                if (targetActivityId.equals(node.id())) {
                    target = node;
                    break;
                }
            }
        }
        if (target == null) {
            throw new IllegalArgumentException("目标节点不是流程定义中的用户任务节点：" + targetActivityId);
        }
        if (target.multiInstance()) {
            throw new IllegalArgumentException("目标节点为多实例节点，暂不支持直接跳转/按节点启动，请改用改派、退回或终止");
        }
    }

    private List<String> assignTasksAtActivity(String procInstId, String activityId, String assignee) {
        List<String> taskIds = new ArrayList<String>();
        for (TaskInfo task : workflowEngine.listActiveTasks(procInstId)) {
            if (activityId.equals(task.taskDefinitionKey())) {
                workflowEngine.setTaskAssignee(task.id(), assignee);
                taskIds.add(task.id());
            }
        }
        return taskIds;
    }

    private String requireValidAssignee(String assignee) {
        String value = requireText(assignee, "目标办理人不能为空");
        if (identityRouter.lookupUser(value) == null) {
            throw new IllegalArgumentException("目标办理人不存在或已停用：" + value);
        }
        return value;
    }

    private String requireOperator(String operator) {
        return requireText(operator, "当前登录人不能为空");
    }

    private String requireReason(String reason) {
        String value = requireText(reason, "操作原因不能为空");
        if (value.length() > 500) {
            throw new IllegalArgumentException("操作原因不能超过 500 个字符");
        }
        return value;
    }

    private String requireText(String value, String message) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            throw new IllegalArgumentException(message);
        }
        return trimmed;
    }

    private void writeAudit(String operator, String procInstId, String procDefId, String taskId,
                            String action, String target, String reason, String result,
                            String errorMessage, String clientIp) {
        BpmProcOpsAudit audit = new BpmProcOpsAudit();
        audit.setId(UUID.randomUUID().toString());
        audit.setOperator(trimToNull(operator) == null ? "UNKNOWN" : trimToNull(operator));
        audit.setProcInstId(trimToNull(procInstId));
        audit.setProcDefId(trimToNull(procDefId));
        audit.setTaskId(trimToNull(taskId));
        audit.setAction(action);
        audit.setTarget(truncate(target, 255));
        audit.setReason(truncate(reason, 500));
        audit.setResult(result);
        audit.setErrorMessage(truncate(errorMessage, 1000));
        audit.setClientIp(truncate(trimToNull(clientIp), 64));
        audit.setCreatedAt(new Date());
        try {
            auditMapper.insert(audit);
        } catch (RuntimeException ex) {
            log.error("写入流程运维审计日志失败 action={} procInstId={}", action, procInstId, ex);
        }
    }

    private static String safeReason(String reason) {
        String value = trimToNull(reason);
        return value == null ? "未填写操作原因" : truncate(value, 500);
    }

    private static String errorMessage(Throwable e) {
        String message = e.getMessage();
        return message == null || message.trim().isEmpty() ? e.getClass().getSimpleName() : message;
    }

    private static String trimJoin(String a, String b) {
        if (a == null) {
            return b;
        }
        if (b == null) {
            return a;
        }
        return a + "/" + b;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
