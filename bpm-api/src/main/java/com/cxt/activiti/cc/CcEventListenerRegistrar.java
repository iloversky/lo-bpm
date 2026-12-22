package com.cxt.activiti.cc;

import com.cxt.api.service.CcNoticeService;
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
 * 知会监听器注册器（U-15c）。
 *
 * <p>Flowable Spring Boot starter 在构建引擎前回调 {@link ProcessEngineConfigurationConfigurer}，
 * 此处把 {@link CcTaskCreatedListener} 追加到全局事件监听器：一处注册、全流程生效。</p>
 */
@Component
public class CcEventListenerRegistrar implements ProcessEngineConfigurationConfigurer {

    private static final Logger LOGGER = LoggerFactory.getLogger(CcEventListenerRegistrar.class);

    @Resource
    private ObjectProvider<CcNoticeService> ccNoticeServiceProvider;

    @Override
    public void configure(SpringProcessEngineConfiguration configuration) {
        if (configuration == null) {
            return;
        }
        CcTaskCreatedListener listener = new CcTaskCreatedListener(ccNoticeServiceProvider);

        FlowableEventDispatcher dispatcher = configuration.getEventDispatcher();
        if (dispatcher != null) {
            dispatcher.addEventListener(listener, FlowableEngineEventType.TASK_CREATED);
            LOGGER.info("已注册全局知会监听器（TASK_CREATED，优先级：事件分发器）");
            return;
        }

        List<FlowableEventListener> current = configuration.getEventListeners();
        List<FlowableEventListener> target = current == null
                ? new ArrayList<>()
                : new ArrayList<>(current);
        target.add(listener);
        configuration.setEventListeners(target);
        LOGGER.info("已注册全局知会监听器（TASK_CREATED，优先级：配置字段），当前监听器数量={}", target.size());
    }
}