package com.cxt.api.service.impl;

import com.cxt.api.mapper.BpmIdentityMapper;
import com.cxt.api.service.BpmIdentityLogService;
import com.cxt.entity.BpmIdentityResolveLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * B-02 解析日志落库，异常吞掉避免影响主流程。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
@Service
public class BpmIdentityLogServiceImpl implements BpmIdentityLogService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BpmIdentityLogServiceImpl.class);

    @Autowired
    private BpmIdentityMapper mapper;

    @Override
    public void record(BpmIdentityResolveLog log) {
        if (log == null) {
            return;
        }
        try {
            mapper.insertResolveLog(log);
        } catch (Exception e) {
            LOGGER.warn("[B-02] 写入参与者解析日志失败（已忽略）：{}", e.getMessage());
        }
    }
}