package com.cxt.api.support;

import com.cxt.api.service.BpmAuditService;
import com.cxt.entity.BpmApiAuditLog;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * B-01 单测用审计记录替身。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class RecordingBpmAuditService implements BpmAuditService {

    public final List<BpmApiAuditLog> logs = new ArrayList<BpmApiAuditLog>();

    @Override
    public void record(BpmApiAuditLog log) {
        if (log != null) {
            if (log.getCreatedAt() == null) {
                log.setCreatedAt(new Date());
            }
            logs.add(log);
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

    public BpmApiAuditLog last() {
        return logs.isEmpty() ? null : logs.get(logs.size() - 1);
    }

    public int count(String action, String result) {
        int count = 0;
        for (BpmApiAuditLog log : logs) {
            if (action.equals(log.getAction()) && (result == null || result.equals(log.getResult()))) {
                count++;
            }
        }
        return count;
    }
}