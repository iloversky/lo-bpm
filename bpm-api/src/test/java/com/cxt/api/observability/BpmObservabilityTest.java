package com.cxt.api.observability;

import com.cxt.api.common.Result;
import com.cxt.api.common.SessionUserHelper;
import com.cxt.api.controller.BpmOpsAdminController;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.Assert;
import org.junit.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import jakarta.servlet.FilterChain;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** B-09 可观测性与运维诊断测试。 */
public class BpmObservabilityTest {

    @Test
    public void traceFilterBindsMdcAndWritesHeaderAndMetrics() throws Exception {
        BpmMetricsService metrics = new BpmMetricsService(new SimpleMeterRegistry());
        BpmTraceFilter filter = new BpmTraceFilter(metrics);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/timeout/tasks");
        req.addHeader(BpmTraceContext.HEADER, "trace-12345678");
        req.addHeader("X-System-Code", "SYS_A");
        MockHttpServletResponse resp = new MockHttpServletResponse();
        AtomicReference<String> inside = new AtomicReference<String>();
        FilterChain chain = (request, response) -> {
            inside.set(BpmTraceContext.currentTraceId());
            Assert.assertEquals("SYS_A", org.slf4j.MDC.get(BpmTraceContext.MDC_TENANT));
            ((MockHttpServletResponse) response).setStatus(200);
        };
        filter.doFilter(req, resp, chain);
        Assert.assertEquals("trace-12345678", inside.get());
        Assert.assertEquals("trace-12345678", resp.getHeader(BpmTraceContext.HEADER));
        Assert.assertNull(org.slf4j.MDC.get(BpmTraceContext.MDC_TRACE_ID));
        Map<String, Object> snap = metrics.snapshot();
        Assert.assertTrue(String.valueOf(snap.get("counters")).contains("bpm_http_requests_total,method=GET,status=200"));
        Assert.assertTrue(String.valueOf(snap.get("avgDurationMs")).contains("GET|200"));
    }

    @Test
    public void traceRejectsUnsafeIncomingHeaderAndGeneratesNewId() {
        String generated = BpmTraceContext.resolveOrCreate("bad id with spaces");
        Assert.assertEquals(32, generated.length());
        Assert.assertTrue(generated.matches("[0-9a-f]{32}"));
        Assert.assertEquals("abc_DEF-123", BpmTraceContext.resolveOrCreate("abc_DEF-123"));
    }

    @Test
    public void diagnosticsHealthReportsDatabaseAndMigrationState() {
        BpmMetricsService metrics = new BpmMetricsService(new SimpleMeterRegistry());
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject("SELECT 1", Integer.class)).thenReturn(1);
        BpmOpsDiagnosticsService svc = new BpmOpsDiagnosticsService(jdbc, null, metrics, null);
        Map<String, Object> health = svc.health();
        Assert.assertEquals("UP", health.get("status"));
        Assert.assertEquals("UP", ((Map<?, ?>) health.get("database")).get("status"));
        Assert.assertEquals("DISABLED", ((Map<?, ?>) health.get("migration")).get("status"));

        BpmOpsDiagnosticsService down = new BpmOpsDiagnosticsService(null, null, metrics, null);
        Assert.assertEquals("DOWN", down.health().get("status"));
    }

    @Test
    public void diagnosticsMetricsAndAuditBounds() {
        BpmMetricsService metrics = new BpmMetricsService(new SimpleMeterRegistry());
        metrics.recordHttp("POST", 200, 30);
        metrics.recordBusiness("SUBMIT", "SUCCESS");
        BpmOpsDiagnosticsService svc = new BpmOpsDiagnosticsService(null, null, metrics, null);
        Map<String, Object> m = svc.metrics();
        Assert.assertNotNull(m.get("http"));
        Assert.assertNotNull(m.get("externalCalls"));
        Assert.assertTrue(svc.audit("SYS_A", "SUBMIT", 999).isEmpty());
    }

    @Test
    public void opsAdminControllerEnforcesAdminSession() {
        BpmOpsDiagnosticsService svc = new BpmOpsDiagnosticsService(null, null,
                new BpmMetricsService(new SimpleMeterRegistry()), null);
        BpmOpsAdminController controller = new BpmOpsAdminController(svc);

        MockHttpServletRequest anonymous = new MockHttpServletRequest();
        ResponseEntity<Result<?>> r401 = controller.metrics(anonymous);
        Assert.assertEquals(HttpStatus.UNAUTHORIZED, r401.getStatusCode());

        MockHttpServletRequest normal = new MockHttpServletRequest();
        normal.getSession(true).setAttribute(SessionUserHelper.LOGIN_USER_ATTR, "ZHANGSAN");
        ResponseEntity<Result<?>> r403 = controller.metrics(normal);
        Assert.assertEquals(HttpStatus.FORBIDDEN, r403.getStatusCode());

        MockHttpServletRequest admin = new MockHttpServletRequest();
        admin.getSession(true).setAttribute(SessionUserHelper.LOGIN_USER_ATTR, "ADMIN");
        ResponseEntity<Result<?>> r200 = controller.metrics(admin);
        Assert.assertEquals(HttpStatus.OK, r200.getStatusCode());
        ResponseEntity<Result<?>> health = controller.health(admin);
        Assert.assertEquals(HttpStatus.SERVICE_UNAVAILABLE, health.getStatusCode());
        ResponseEntity<Result<?>> audit = controller.audit(null, null, 10, admin);
        Assert.assertEquals(HttpStatus.OK, audit.getStatusCode());
    }
}