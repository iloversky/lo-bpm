package com.cxt.config;

import com.cxt.api.event.BpmTodoIntegrationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 四期 Q-23：Outbox 定时分发调度（统一待办事件自动重试/投递）。
 *
 * <p>默认 60 秒扫描一次；可通过 bpm.todo.dispatch.enabled=false 关闭。</p>
 */
@Configuration
@EnableScheduling
public class BpmSchedulingConfig {

    private static final Logger LOGGER = LoggerFactory.getLogger(BpmSchedulingConfig.class);

    private final BpmTodoIntegrationService todoIntegrationService;

    public BpmSchedulingConfig(BpmTodoIntegrationService todoIntegrationService) {
        this.todoIntegrationService = todoIntegrationService;
    }

    @Scheduled(fixedDelayString = "${bpm.todo.dispatch-interval-ms:60000}", initialDelayString = "${bpm.todo.dispatch-initial-delay-ms:30000}")
    public void dispatchOutbox() {
        if (!todoIntegrationService.isDispatchEnabled()) {
            return;
        }
        try {
            todoIntegrationService.dispatchNow();
        } catch (Exception e) {
            LOGGER.warn("Outbox 定时分发失败：{}", e.getMessage());
        }
    }
}