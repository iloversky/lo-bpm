package com.cxt.api.support;

/**
 * 发起人终止流程所需的 Flowable 操作抽象。
 *
 * <p>隔离服务层与 Flowable 引擎接口，便于单测注入 Fake；生产实现见
 * {@link FlowableStartedInstanceGateway}。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public interface StartedInstanceGateway {

    /**
     * 按实例号查询历史实例的最小信息。
     *
     * @param procInstId 流程实例号
     * @return 实例信息；不存在返回 null
     */
    StartedInstanceInfo findInstance(String procInstId);

    /**
     * 终止运行中的流程实例（删除运行时实例并记录删除原因）。
     *
     * @param procInstId 流程实例号
     * @param reason     终止原因
     */
    void deleteInstance(String procInstId, String reason);
}
