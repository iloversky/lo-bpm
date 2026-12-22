package com.cxt.api.service.impl;

import com.cxt.api.mapper.BpmAuthMapper;
import com.cxt.api.service.BpmAuditService;
import com.cxt.entity.BpmApiAuditLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.Date;
import java.util.UUID;

/**
 * B-01 审计日志服务实现。
 *
 * <p>审计是旁路能力：写入失败只记日志，不影响鉴权与业务主流程；
 * 字段统一截断到表长度，禁止调用方传入明文 Token / Secret。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
@Service
public class BpmAuditServiceImpl implements BpmAuditService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BpmAuditServiceImpl.class);

    @Resource
    private BpmAuthMapper bpmAuthMapper;

    @Override
    public void record(BpmApiAuditLog log) {
        if (log == null) {
            return;
        }
        try {
            if (log.getId() == null || log.getId().trim().isEmpty()) {
                log.setId(UUID.randomUUID().toString());
            }
            log.setSystemCode(truncate(log.getSystemCode(), 32));
            log.setTokenId(truncate(log.getTokenId(), 64));
            log.setAction(truncate(defaultIfBlank(log.getAction(), "UNKNOWN"), 64));
            log.setTarget(truncate(log.getTarget(), 255));
            log.setResult(truncate(defaultIfBlank(log.getResult(), "UNKNOWN"), 32));
            log.setRequestUri(truncate(log.getRequestUri(), 512));
            log.setRequestMethod(truncate(log.getRequestMethod(), 16));
            log.setClientIp(truncate(log.getClientIp(), 64));
            log.setDetail(truncate(log.getDetail(), 1000));
            if (log.getCreatedAt() == null) {
                log.setCreatedAt(new Date());
            }
            bpmAuthMapper.insertAudit(log);
        } catch (Exception e) {
            LOGGER.warn("写入 B-01 审计日志失败，action={}，systemCode={}：{}",
                    log.getAction(), log.getSystemCode(), e.getMessage());
        }
    }

    @Override
    public void record(String systemCode, String tokenId, String action, String target, String result,
                       String requestUri, String requestMethod, String clientIp, String detail) {
        BpmApiAuditLog log = new BpmApiAuditLog();
        log.setSystemCode(systemCode);
        log.setTokenId(tokenId);
        log.setAction(action);
        log.setTarget(target);
        log.setResult(result);
        log.setRequestUri(requestUri);
        log.setRequestMethod(requestMethod);
        log.setClientIp(clientIp);
        log.setDetail(detail);
        record(log);
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static String defaultIfBlank(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value;
    }
}