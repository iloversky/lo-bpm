package com.cxt.api.service.impl;

import com.cxt.api.support.InMemoryBpmAuthMapper;
import com.cxt.entity.BpmApiAuditLog;
import org.junit.Assert;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * B-01 审计服务实现单测。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmAuditServiceImplTest {

    @Test
    public void recordShouldFillIdAndTimeAndInsert() {
        InMemoryBpmAuthMapper mapper = new InMemoryBpmAuthMapper();
        BpmAuditServiceImpl service = new BpmAuditServiceImpl();
        ReflectionTestUtils.setField(service, "bpmAuthMapper", mapper);

        BpmApiAuditLog log = new BpmApiAuditLog();
        log.setSystemCode("SYS_A");
        log.setAction("TOKEN_ISSUE");
        log.setResult("SUCCESS");
        service.record(log);

        Assert.assertEquals(1, mapper.audits.size());
        Assert.assertNotNull(mapper.audits.get(0).getId());
        Assert.assertNotNull(mapper.audits.get(0).getCreatedAt());
    }

    @Test
    public void recordShouldTruncateOverlongFieldsAndDefaultBlankActionResult() {
        InMemoryBpmAuthMapper mapper = new InMemoryBpmAuthMapper();
        BpmAuditServiceImpl service = new BpmAuditServiceImpl();
        ReflectionTestUtils.setField(service, "bpmAuthMapper", mapper);

        BpmApiAuditLog log = new BpmApiAuditLog();
        log.setSystemCode(repeat("S", 100));
        log.setTokenId(repeat("T", 100));
        log.setTarget(repeat("G", 400));
        log.setRequestUri(repeat("U", 900));
        log.setClientIp(repeat("I", 100));
        log.setDetail(repeat("D", 2000));
        service.record(log);

        BpmApiAuditLog saved = mapper.audits.get(0);
        Assert.assertEquals(32, saved.getSystemCode().length());
        Assert.assertEquals(64, saved.getTokenId().length());
        Assert.assertEquals(255, saved.getTarget().length());
        Assert.assertEquals(512, saved.getRequestUri().length());
        Assert.assertEquals(64, saved.getClientIp().length());
        Assert.assertEquals(1000, saved.getDetail().length());
        Assert.assertEquals("UNKNOWN", saved.getAction());
        Assert.assertEquals("UNKNOWN", saved.getResult());
    }

    @Test
    public void recordShouldSwallowMapperException() {
        InMemoryBpmAuthMapper mapper = new InMemoryBpmAuthMapper() {
            @Override
            public int insertAudit(BpmApiAuditLog log) {
                throw new RuntimeException("db down");
            }
        };
        BpmAuditServiceImpl service = new BpmAuditServiceImpl();
        ReflectionTestUtils.setField(service, "bpmAuthMapper", mapper);

        service.record("SYS", null, "AUTH_DENIED", "/x", "DENIED", "/x", "GET", "127.0.0.1", "reason=X");
        Assert.assertEquals(0, mapper.audits.size());
    }

    @Test
    public void convenienceRecordShouldCopyAllFieldsAndIgnoreNull() {
        InMemoryBpmAuthMapper mapper = new InMemoryBpmAuthMapper();
        BpmAuditServiceImpl service = new BpmAuditServiceImpl();
        ReflectionTestUtils.setField(service, "bpmAuthMapper", mapper);

        service.record(null);
        service.record("SYS", "T1", "API_ACCESS", "/a", "SUCCESS", "/a", "GET", "1.1.1.1", "ok");

        Assert.assertEquals(1, mapper.audits.size());
        BpmApiAuditLog saved = mapper.audits.get(0);
        Assert.assertEquals("SYS", saved.getSystemCode());
        Assert.assertEquals("T1", saved.getTokenId());
        Assert.assertEquals("API_ACCESS", saved.getAction());
        Assert.assertEquals("/a", saved.getTarget());
        Assert.assertEquals("SUCCESS", saved.getResult());
        Assert.assertEquals("1.1.1.1", saved.getClientIp());
        Assert.assertEquals("ok", saved.getDetail());
    }

    private static String repeat(String s, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append(s);
        }
        return sb.toString();
    }
}