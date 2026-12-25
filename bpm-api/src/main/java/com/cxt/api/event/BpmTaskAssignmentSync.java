package com.cxt.api.event;

import jakarta.annotation.Resource;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.TaskService;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.task.api.Task;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 任务办理人落定后的补发与同步。
 *
 * <p>引擎在 {@code complete()} 内部即派发 TASK_CREATED，此时平台尚未按“下一节点处理人”
 * 后置写入办理人，导致待办通知被跳过、待办推送 payload 的 assignee 为空、超时登记
 * 的办理人为 NULL。因此 TASK_CREATED 在办理人为空时改为延后发布，由本类在
 * {@code setAssignee} 之后补发一次，并同步回写超时登记的办理人。</p>
 */
@Component
public class BpmTaskAssignmentSync {

    private static final Logger LOGGER = LoggerFactory.getLogger(BpmTaskAssignmentSync.class);

    @Resource
    private TaskService taskService;

    @Resource
    private RepositoryService repositoryService;

    @Resource
    private JdbcTemplate jdbcTemplate;

    private final ObjectProvider<BpmTodoIntegrationService> todoServiceProvider;
    private final ObjectProvider<BpmTodoNotifier> todoNotifierProvider;

    public BpmTaskAssignmentSync(ObjectProvider<BpmTodoIntegrationService> todoServiceProvider,
                                 ObjectProvider<BpmTodoNotifier> todoNotifierProvider) {
        this.todoServiceProvider = todoServiceProvider;
        this.todoNotifierProvider = todoNotifierProvider;
    }

    /**
     * 办理人写入后同步：回写超时登记 + 补发待办事件与待办通知。
     */
    public void afterAssigned(String taskId) {
        if (taskId == null || taskId.trim().isEmpty()) {
            return;
        }
        Task task;
        try {
            task = taskService.createTaskQuery().taskId(taskId).singleResult();
        } catch (Exception e) {
            LOGGER.debug("办理人同步跳过，任务不可查询 taskId={}: {}", taskId, e.getMessage());
            return;
        }
        if (task == null || task.getAssignee() == null || task.getAssignee().trim().isEmpty()) {
            return;
        }
        String assignee = task.getAssignee().trim();
        syncTimeoutAssignee(taskId, assignee);
        publishTodo(task, assignee);
    }

    private void syncTimeoutAssignee(String taskId, String assignee) {
        try {
            jdbcTemplate.update("UPDATE bpm_task_timeout SET assignee = ?, updated_at = NOW() "
                    + "WHERE task_id = ? AND status = 'ACTIVE'", assignee, taskId);
        } catch (Exception e) {
            LOGGER.debug("回写超时登记办理人失败 taskId={}: {}", taskId, e.getMessage());
        }
    }

    private void publishTodo(Task task, String assignee) {
        String systemCode = systemCodeOf(task);
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("taskId", task.getId());
        payload.put("taskName", task.getName());
        payload.put("taskDefinitionKey", task.getTaskDefinitionKey());
        payload.put("processInstanceId", task.getProcessInstanceId());
        payload.put("processDefinitionId", task.getProcessDefinitionId());
        payload.put("processDefinitionKey", procDefKeyOf(task.getProcessDefinitionId()));
        payload.put("assignee", assignee);
        payload.put("systemCode", systemCode);
        payload.put("timestamp", System.currentTimeMillis());
        try {
            BpmTodoIntegrationService service = todoServiceProvider == null ? null : todoServiceProvider.getIfAvailable();
            if (service != null) {
                service.publishTaskEvent(systemCode, "TASK_CREATED", task.getId(), payload, 5);
            }
            BpmTodoNotifier notifier = todoNotifierProvider == null ? null : todoNotifierProvider.getIfAvailable();
            if (notifier != null) {
                notifier.notifyTaskCreated(systemCode, task.getId(), task.getName(),
                        task.getTaskDefinitionKey(), task.getProcessInstanceId(),
                        procDefKeyOf(task.getProcessDefinitionId()), assignee, task.getDueDate(), null);
            }
        } catch (Exception e) {
            LOGGER.warn("办理人落定后补发待办失败（已忽略）：taskId={}，err={}", task.getId(), e.getMessage());
        }
    }

    private String systemCodeOf(Task task) {
        try {
            Object variable = taskService.getVariable(task.getId(), "systemCode");
            if (variable != null && !String.valueOf(variable).trim().isEmpty()) {
                return String.valueOf(variable).trim();
            }
        } catch (Exception ignore) {
            // ignore
        }
        try {
            ProcessDefinition def = repositoryService.createProcessDefinitionQuery()
                    .processDefinitionId(task.getProcessDefinitionId()).singleResult();
            if (def != null && def.getCategory() != null && !def.getCategory().trim().isEmpty()) {
                return def.getCategory().trim();
            }
        } catch (Exception ignore) {
            // ignore
        }
        return "GLOBAL";
    }

    private static String procDefKeyOf(String procDefId) {
        if (procDefId == null) {
            return null;
        }
        int index = procDefId.indexOf(':');
        return index < 0 ? procDefId : procDefId.substring(0, index);
    }

    /** 供上层判断是否需要延后发布（TASK_CREATED 且办理人为空） */
    public static boolean shouldDefer(String assignee) {
        return assignee == null || assignee.trim().isEmpty();
    }

    /** 当前时间，便于测试替换 */
    protected Date now() {
        return new Date();
    }
}