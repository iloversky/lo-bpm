package com.cxt.api.service;

import com.cxt.entity.BpmApiAuditLog;

/**
 * B-01 审计日志服务。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public interface BpmAuditService {

    /**
     * 写入审计日志（内部吞掉写入异常，不影响主业务响应）。
     *
     * @param log 审计记录
     */
    void record(BpmApiAuditLog log);

    /**
     * 便捷写入审计日志。
     *
     * @param systemCode    业务系统编码，可空
     * @param tokenId       Token id，可空
     * @param action        动作
     * @param target        操作目标
     * @param result        结果：SUCCESS / DENIED / SHADOW_DENIED / ERROR
     * @param requestUri    请求路径，可空
     * @param requestMethod HTTP 方法，可空
     * @param clientIp      客户端 IP，可空
     * @param detail        补充说明（禁止放明文 Token / Secret）
     */
    void record(String systemCode, String tokenId, String action, String target, String result,
                String requestUri, String requestMethod, String clientIp, String detail);
}