package com.cxt.activiti.todo;

import com.cxt.api.event.BpmTodoIntegrationService;
import com.cxt.engine.WorkflowEngine;
import org.flowable.common.engine.api.delegate.event.AbstractFlowableEventListener;
import org.flowable.common.engine.api.delegate.event.FlowableEntityEvent;
import org.flowable.common.engine.api.delegate.event.FlowableEngineEventType;
import org.flowable.common.engine.api.delegate.event.FlowableEvent;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.flowable.engine.impl.util.CommandContextUtil;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.task.service.impl.persistence.entity.TaskEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 四期 Q-23：Flowable 任务生命周期统一待办监听器。
 *
 * <p>监听 TASK_CREATED / TASK_COMPLETED，写入 Outbox（幂等键 todo:EVENT:taskId），由分发器推送给业务系统。</p>
 */
public class TodoTaskEventListener extends AbstractFlowableEventListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(TodoTaskEventListener.class);

    private final ObjectProvider<BpmTodoIntegrationService> todoServiceProvider;

    public TodoTaskEventListener(ObjectProvider<BpmTodoIntegrationService> todoServiceProvider) {
        this.todoServiceProvider = todoServiceProvider;
    }

    @Override
    public void onEvent(FlowableEvent event) {
        if (event == null || !(event instanceof FlowableEntityEvent)) {
            return;
        }
        FlowableEngineEventType type = (FlowableEngineEventType) event.getType();
        if (type != FlowableEngineEventType.TASK_CREATED && type != FlowableEngineEventType.TASK_COMPLETED) {
            return;
        }
        Object entity = ((FlowableEntityEvent) event).getEntity();
        if (!(entity instanceof TaskEntity)) {
            return;
        }
        TaskEntity task = (TaskEntity) entity;
        try {
            BpmTodoIntegrationService service = todoServiceProvider.getObject();
            if (service == null) {
                return;
            }
            String eventType = type == FlowableEngineEventType.TASK_CREATED ? "TASK_CREATED" : "TASK_COMPLETED";
            String systemCode = systemCodeOf(task);
            Map<String, Object> payload = new LinkedHashMap<String, Object>();
            payload.put("taskId", task.getId());
            payload.put("taskName", task.getName());
            payload.put("taskDefinitionKey", task.getTaskDefinitionKey());
            payload.put("processInstanceId", task.getProcessInstanceId());
            payload.put("processDefinitionId", task.getProcessDefinitionId());
            payload.put("processDefinitionKey", procDefKeyOf(task.getProcessDefinitionId()));
            payload.put("assignee", task.getAssignee());
            payload.put("systemCode", systemCode);
            payload.put("timestamp", System.currentTimeMillis());
            service.publishTaskEvent(systemCode, eventType, task.getId(), payload, 5);
        } catch (Exception e) {
            LOGGER.warn("发布统一待办事件失败（已忽略，不影响流程）：taskId={}，type={}，err={}",
                    task.getId(), type, e.getMessage());
        }
    }

    @Override
    public boolean isFailOnException() {
        return false;
    }

    private String systemCodeOf(TaskEntity task) {
        try {
            Object variable = task.getVariable("systemCode");
            if (variable != null && !String.valueOf(variable).trim().isEmpty()) {
                return String.valueOf(variable).trim();
            }
        } catch (Exception ignore) {
            // ignore
        }
        try {
            ProcessEngineConfigurationImpl config = CommandContextUtil.getProcessEngineConfiguration();
            if (config != null) {
                RepositoryService repositoryService = config.getRepositoryService();
                if (repositoryService != null && task.getProcessDefinitionId() != null) {
                    ProcessDefinition def = repositoryService.createProcessDefinitionQuery()
                            .processDefinitionId(task.getProcessDefinitionId()).singleResult();
                    if (def != null && def.getCategory() != null && !def.getCategory().trim().isEmpty()) {
                        return def.getCategory().trim();
                    }
                }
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
}