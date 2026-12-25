package com.cxt.api.timeout;

import com.cxt.engine.WorkflowEngine;
import com.cxt.engine.WorkflowEngine.TaskInfo;
import com.cxt.entity.BpmTaskTimeout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * B-04 默认动作网关：自动跳过通过 Flowable 真正完成任务并写入审批意见；未接入引擎时仅记录日志。
 */
@Component
public class LoggingBpmTaskActionGateway implements BpmTaskActionGateway {
    private static final Logger log = LoggerFactory.getLogger(LoggingBpmTaskActionGateway.class);

    private final ObjectProvider<WorkflowEngine> workflowEngineProvider;

    @Autowired
    public LoggingBpmTaskActionGateway(ObjectProvider<WorkflowEngine> workflowEngineProvider) {
        this.workflowEngineProvider = workflowEngineProvider;
    }

    @Override
    public boolean autoPass(String systemCode, BpmTaskTimeout task, String opinion) {
        WorkflowEngine engine = workflowEngineProvider == null ? null : workflowEngineProvider.getIfAvailable();
        if (engine == null) {
            log.info("[B-04] 未接入流程引擎，仅记录自动通过受理 systemCode={} taskId={} opinion={}",
                    systemCode, task.getTaskId(), opinion);
            return true;
        }
        try {
            TaskInfo live = engine.getTask(task.getTaskId());
            if (live == null) {
                log.warn("[B-04] 自动跳过失败：流程任务不存在或已结束 taskId={}", task.getTaskId());
                return false;
            }
            String procInstId = task.getProcInstId() == null ? live.processInstanceId() : task.getProcInstId();
            if (procInstId != null && !procInstId.trim().isEmpty()) {
                engine.addComment(task.getTaskId(), procInstId, opinion);
            }
            engine.completeTask(task.getTaskId(), new java.util.LinkedHashMap<String, Object>());
            log.info("[B-04] 超时自动跳过已提交任务 systemCode={} taskId={} nodeId={}",
                    systemCode, task.getTaskId(), task.getNodeId());
            return true;
        } catch (Exception e) {
            log.warn("[B-04] 自动跳过提交失败 taskId={}: {}", task.getTaskId(), e.getMessage());
            return false;
        }
    }

    @Override
    public void escalate(String systemCode, BpmTaskTimeout task, String targetUser, String message) {
        log.info("[B-04] 超时升级通知 systemCode={} taskId={} target={} message={}",
                systemCode, task.getTaskId(), targetUser, message);
    }
}