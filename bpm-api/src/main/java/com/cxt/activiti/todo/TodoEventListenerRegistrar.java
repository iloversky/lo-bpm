package com.cxt.activiti.todo;

import com.cxt.api.event.BpmTodoIntegrationService;
import com.cxt.api.event.BpmTodoNotifier;
import org.flowable.common.engine.api.delegate.event.FlowableEventDispatcher;
import org.flowable.common.engine.api.delegate.event.FlowableEventListener;
import org.flowable.common.engine.api.delegate.event.FlowableEngineEventType;
import org.flowable.spring.SpringProcessEngineConfiguration;
import org.flowable.spring.boot.ProcessEngineConfigurationConfigurer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * 四期 Q-23：统一待办任务事件监听器注册器。
 */
@Component
public class TodoEventListenerRegistrar implements ProcessEngineConfigurationConfigurer {

    private static final Logger LOGGER = LoggerFactory.getLogger(TodoEventListenerRegistrar.class);

    @Resource
    private ObjectProvider<BpmTodoIntegrationService> todoServiceProvider;

    @Resource
    private ObjectProvider<BpmTodoNotifier> todoNotifierProvider;

    @Override
    public void configure(SpringProcessEngineConfiguration configuration) {
        if (configuration == null) {
            return;
        }
        TodoTaskEventListener listener = new TodoTaskEventListener(todoServiceProvider, todoNotifierProvider);
        FlowableEventDispatcher dispatcher = configuration.getEventDispatcher();
        if (dispatcher != null) {
            dispatcher.addEventListener(listener, FlowableEngineEventType.TASK_CREATED);
            dispatcher.addEventListener(listener, FlowableEngineEventType.TASK_COMPLETED);
            LOGGER.info("已注册全局统一待办监听器（TASK_CREATED / TASK_COMPLETED）");
            return;
        }
        List<FlowableEventListener> current = configuration.getEventListeners();
        List<FlowableEventListener> target = current == null ? new ArrayList<FlowableEventListener>() : new ArrayList<FlowableEventListener>(current);
        target.add(listener);
        configuration.setEventListeners(target);
        LOGGER.info("已注册全局统一待办监听器（配置字段模式），当前监听器数量={}", target.size());
    }
}