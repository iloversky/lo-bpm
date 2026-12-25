package com.cxt.api.timeout;

import org.flowable.common.engine.api.delegate.event.FlowableEventDispatcher;
import org.flowable.common.engine.api.delegate.event.FlowableEventListener;
import org.flowable.common.engine.api.delegate.event.FlowableEngineEventType;
import org.flowable.spring.SpringProcessEngineConfiguration;
import org.flowable.spring.boot.ProcessEngineConfigurationConfigurer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 超时监听器注册器：统一注册任务创建/完成/删除事件，自动维护超时任务记录。
 */
@Component
public class BpmTimeoutEventListenerRegistrar implements ProcessEngineConfigurationConfigurer {

    private static final Logger LOGGER = LoggerFactory.getLogger(BpmTimeoutEventListenerRegistrar.class);

    private final ObjectProvider<BpmTimeoutServiceImpl> timeoutServiceProvider;
    private final JdbcTemplate jdbcTemplate;

    public BpmTimeoutEventListenerRegistrar(ObjectProvider<BpmTimeoutServiceImpl> timeoutServiceProvider,
                                            JdbcTemplate jdbcTemplate) {
        this.timeoutServiceProvider = timeoutServiceProvider;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void configure(SpringProcessEngineConfiguration configuration) {
        if (configuration == null) {
            return;
        }
        BpmTimeoutTaskListener listener = new BpmTimeoutTaskListener(timeoutServiceProvider, jdbcTemplate);
        FlowableEventDispatcher dispatcher = configuration.getEventDispatcher();
        if (dispatcher != null) {
            dispatcher.addEventListener(listener, FlowableEngineEventType.TASK_CREATED);
            dispatcher.addEventListener(listener, FlowableEngineEventType.TASK_COMPLETED);
            LOGGER.info("已注册全局超时监听器（TASK_CREATED / TASK_COMPLETED）");
            return;
        }
        List<FlowableEventListener> current = configuration.getEventListeners();
        List<FlowableEventListener> target = current == null ? new ArrayList<FlowableEventListener>()
                : new ArrayList<FlowableEventListener>(current);
        target.add(listener);
        configuration.setEventListeners(target);
        LOGGER.info("已注册全局超时监听器（配置字段），当前监听器数量={}", target.size());
    }
}