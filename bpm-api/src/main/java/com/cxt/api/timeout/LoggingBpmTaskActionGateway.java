package com.cxt.api.timeout;

import com.cxt.entity.BpmTaskTimeout;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * B-04 默认动作网关：记录审计日志并视为受理；接入 Flowable/Activiti 引擎时由实现替换。
 */
@Component
public class LoggingBpmTaskActionGateway implements BpmTaskActionGateway {
    private static final Logger log = LoggerFactory.getLogger(LoggingBpmTaskActionGateway.class);

    @Override
    public boolean autoPass(String systemCode, BpmTaskTimeout task, String opinion) {
        log.info("[B-04] 默认自动通过网关受理 systemCode={} taskId={} opinion={}", systemCode, task.getTaskId(), opinion);
        return true;
    }

    @Override
    public void escalate(String systemCode, BpmTaskTimeout task, String targetUser, String message) {
        log.info("[B-04] 默认升级动作 systemCode={} taskId={} target={} message={}",
                systemCode, task.getTaskId(), targetUser, message);
    }
}
