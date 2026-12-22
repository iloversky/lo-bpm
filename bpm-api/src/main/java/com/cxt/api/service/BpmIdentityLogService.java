package com.cxt.api.service;

import com.cxt.entity.BpmIdentityResolveLog;

/**
 * B-02 参与者解析审计日志服务（写入失败不阻断业务）。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public interface BpmIdentityLogService {

    void record(BpmIdentityResolveLog log);
}