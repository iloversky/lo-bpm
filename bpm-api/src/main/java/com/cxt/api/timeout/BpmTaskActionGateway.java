package com.cxt.api.timeout;

import com.cxt.entity.BpmTaskTimeout;

/**
 * 超时自动通过与升级动作网关（B-04）。
 * 默认实现只记录审计日志；真正操作流程引擎（提交系统意见 / 转交领导）由 WorkflowEngine 适配层实现本接口接入。
 */
public interface BpmTaskActionGateway {
    /**
     * @return true 表示自动通过指令已成功提交；false 或抛异常表示失败，下一轮扫描重试
     */
    boolean autoPass(String systemCode, BpmTaskTimeout task, String opinion);

    /**
     * 升级通知：可选的待办转交 / 加签动作，默认仅通知不转交。
     */
    default void escalate(String systemCode, BpmTaskTimeout task, String targetUser, String message) {
        // 可选扩展
    }
}
