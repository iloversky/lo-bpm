package com.cxt.activiti.cc;

import com.cxt.api.service.CcNoticeService;
import com.cxt.api.support.CcTaskContext;
import org.flowable.common.engine.api.delegate.event.AbstractFlowableEventListener;
import org.flowable.common.engine.api.delegate.event.FlowableEntityEvent;
import org.flowable.common.engine.api.delegate.event.FlowableEngineEventType;
import org.flowable.common.engine.api.delegate.event.FlowableEvent;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.history.HistoricProcessInstance;
import org.flowable.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.flowable.engine.impl.persistence.entity.ExecutionEntity;
import org.flowable.engine.impl.util.CommandContextUtil;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.task.api.history.HistoricTaskInstance;
import org.flowable.task.service.impl.persistence.entity.TaskEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;
import java.util.function.Supplier;

/**
 * 知会生成全局监听器（U-15c / Q-17 Flowable 7.2 适配）。
 */
public class CcTaskCreatedListener extends AbstractFlowableEventListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(CcTaskCreatedListener.class);
    private static final String[] START_USER_VARIABLES = {"initiator", "startUser", "startUserId"};
    private static final String[] SUBMIT_USER_VARIABLES = {"submitUser"};

    private final ObjectProvider<CcNoticeService> ccNoticeServiceProvider;

    public CcTaskCreatedListener(ObjectProvider<CcNoticeService> ccNoticeServiceProvider) {
        this.ccNoticeServiceProvider = ccNoticeServiceProvider;
    }

    @Override
    public void onEvent(FlowableEvent event) {
        if (event == null || event.getType() != FlowableEngineEventType.TASK_CREATED) {
            return;
        }
        if (!(event instanceof FlowableEntityEvent)) {
            return;
        }
        Object entity = ((FlowableEntityEvent) event).getEntity();
        if (!(entity instanceof TaskEntity)) {
            return;
        }
        TaskEntity task = (TaskEntity) entity;
        try {
            CcNoticeService service = ccNoticeServiceProvider.getObject();
            if (service == null) {
                return;
            }
            service.notifyOnTaskCreated(buildContext(task));
        } catch (Exception e) {
            LOGGER.warn("生成知会记录失败（已忽略，不影响流程）：taskId={}，taskDefKey={}，procInstId={}",
                    task.getId(), task.getTaskDefinitionKey(), task.getProcessInstanceId(), e);
        }
    }

    @Override
    public boolean isFailOnException() {
        return false;
    }

    CcTaskContext buildContext(TaskEntity task) {
        CcTaskContext context = new CcTaskContext();
        String procDefId = task.getProcessDefinitionId();
        context.setProcDefId(procDefId);
        context.setProcDefKey(procDefKeyOf(procDefId));
        context.setProcInstId(task.getProcessInstanceId());
        context.setTaskId(task.getId());
        context.setNodeId(task.getTaskDefinitionKey());
        context.setNodeName(task.getName());
        context.setAssignee(task.getAssignee());

        ExecutionEntity processInstance = null;
        try {
            if (task.getProcessInstanceId() != null) {
                processInstance = CommandContextUtil.getExecutionEntityManager().findById(task.getProcessInstanceId());
            }
        } catch (Exception e) {
            LOGGER.debug("取流程实例失败，继续用空值：taskId={}", task.getId(), e);
        }
        context.setBusKey(businessKeyOf(processInstance));
        context.setProcName(procNameOf(procDefId, context.getProcDefKey()));
        context.setStartUserId(startUserOf(processInstance, task.getProcessInstanceId()));
        context.setSubmitUser(submitUserOf(processInstance, task.getProcessInstanceId()));

        final ExecutionEntity scope = processInstance;
        final TaskEntity taskScope = task;
        context.setVariableReader(name -> {
            try {
                Object value = taskScope.getVariable(name);
                if (value != null) {
                    return value;
                }
            } catch (Exception e) {
                LOGGER.debug("读取任务变量失败：name={}", name, e);
            }
            if (scope == null) {
                return null;
            }
            try {
                return scope.getVariable(name);
            } catch (Exception e) {
                LOGGER.debug("读取流程变量失败：name={}", name, e);
                return null;
            }
        });
        return context;
    }

    private <T> T withEngineService(Supplier<T> configService, java.util.function.Function<ProcessEngineConfigurationImpl, T> resolver) {
        try {
            ProcessEngineConfigurationImpl config = CommandContextUtil.getProcessEngineConfiguration();
            if (config == null) {
                return null;
            }
            return resolver.apply(config);
        } catch (Exception e) {
            LOGGER.debug("获取引擎服务失败", e);
            return null;
        }
    }

    String procDefKeyOf(String procDefId) {
        if (procDefId == null) {
            return null;
        }
        int index = procDefId.indexOf(':');
        String key = index < 0 ? procDefId : procDefId.substring(0, index);
        return key.trim().isEmpty() ? null : key.trim();
    }

    String businessKeyOf(ExecutionEntity processInstance) {
        if (processInstance == null) {
            return null;
        }
        try {
            String busKey = processInstance.getBusinessKey();
            return busKey == null || busKey.trim().isEmpty() ? null : busKey.trim();
        } catch (Exception e) {
            LOGGER.debug("读取业务单号失败", e);
            return null;
        }
    }

    String procNameOf(String procDefId, String procDefKey) {
        if (procDefId == null) {
            return procDefKey;
        }
        try {
            String name = withEngineService(null, config -> {
                RepositoryService repositoryService = config.getRepositoryService();
                if (repositoryService == null) {
                    return null;
                }
                ProcessDefinition definition = repositoryService.createProcessDefinitionQuery()
                        .processDefinitionId(procDefId)
                        .singleResult();
                return definition == null ? null : definition.getName();
            });
            if (name != null && !name.trim().isEmpty()) {
                return name.trim();
            }
        } catch (Exception e) {
            LOGGER.debug("读取流程名称失败：procDefId={}", procDefId, e);
        }
        return procDefKey;
    }

    String startUserOf(ExecutionEntity processInstance, String procInstId) {
        String fromVariable = firstVariable(processInstance, START_USER_VARIABLES);
        if (fromVariable != null) {
            return fromVariable;
        }
        if (procInstId == null) {
            return null;
        }
        try {
            String startUser = withEngineService(null, config -> {
                HistoryService historyService = config.getHistoryService();
                if (historyService == null) {
                    return null;
                }
                HistoricProcessInstance historic = historyService.createHistoricProcessInstanceQuery()
                        .processInstanceId(procInstId)
                        .singleResult();
                return historic == null ? null : historic.getStartUserId();
            });
            if (startUser != null && !startUser.trim().isEmpty()) {
                return startUser.trim();
            }
        } catch (Exception e) {
            LOGGER.debug("读取发起人失败：procInstId={}", procInstId, e);
        }
        return null;
    }

    String submitUserOf(ExecutionEntity processInstance, String procInstId) {
        String fromVariable = firstVariable(processInstance, SUBMIT_USER_VARIABLES);
        if (fromVariable != null) {
            return fromVariable;
        }
        if (procInstId == null) {
            return null;
        }
        try {
            String assignee = withEngineService(null, config -> {
                HistoryService historyService = config.getHistoryService();
                if (historyService == null) {
                    return null;
                }
                List<HistoricTaskInstance> finished = historyService.createHistoricTaskInstanceQuery()
                        .processInstanceId(procInstId)
                        .finished()
                        .orderByHistoricTaskInstanceEndTime()
                        .desc()
                        .listPage(0, 1);
                return finished == null || finished.isEmpty() ? null : finished.get(0).getAssignee();
            });
            if (assignee != null && !assignee.trim().isEmpty()) {
                return assignee.trim();
            }
        } catch (Exception e) {
            LOGGER.debug("读取上一办理人失败：procInstId={}", procInstId, e);
        }
        return null;
    }

    String firstVariable(ExecutionEntity scope, String[] names) {
        if (scope == null) {
            return null;
        }
        for (String name : names) {
            try {
                Object value = scope.getVariable(name);
                if (value != null && !String.valueOf(value).trim().isEmpty()) {
                    return String.valueOf(value).trim();
                }
            } catch (Exception e) {
                LOGGER.debug("读取流程变量失败：name={}", name, e);
            }
        }
        return null;
    }
}