package com.cxt.api.config;

import com.cxt.api.auth.BpmAuthIpMatcher;
import com.cxt.api.auth.BpmRateLimiter;
import com.cxt.api.auth.BpmAuthInterceptor;
import com.cxt.api.dto.BpmSystemRegisterRequest;
import com.cxt.api.event.BpmNotifyConfigService;
import com.cxt.api.event.BpmOutboxService;
import com.cxt.api.event.BpmTodoIntegrationService;
import com.cxt.api.identity.BpmIdentityInterfaceService;
import com.cxt.api.service.BpmAuthService;
import com.cxt.api.service.impl.BpmSystemCredentialService;
import com.cxt.api.timeout.BpmTimeoutModels;
import com.cxt.api.timeout.BpmTimeoutPolicyService;
import com.cxt.api.timeout.BpmTimeoutServiceImpl;
import com.cxt.engine.WorkflowEngine;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.FixMethodOrder;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.MethodSorters;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.junit4.SpringRunner;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * 四期 Q-19~Q-25 配置中心与对接能力集成测试（真实 MySQL + 本地 HTTP 测试服务）。
 */
@RunWith(SpringRunner.class)
@SpringBootTest
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public class Q19Q26ConfigCenterIntegrationTest {

    private static final String SUFFIX = Integer.toHexString((int) (System.currentTimeMillis() % 0xFFFFF));
    private static final String SYS = "Q26_" + SUFFIX;
    private static HttpServer server;
    private static int port;
    private static final List<String> received = new CopyOnWriteArrayList<String>();
    private static final List<String> authHeaders = new CopyOnWriteArrayList<String>();
    private static final AtomicInteger agentCalls = new AtomicInteger(0);
    private static final AtomicInteger todoPushCalls = new AtomicInteger(0);
    private static final AtomicInteger todoCompleteCalls = new AtomicInteger(0);

    @Autowired
    private BpmConfigCenterService configCenter;
    @Autowired
    private BpmSystemCredentialService credentialService;
    @Autowired
    private BpmAuthService authService;
    @Autowired
    private BpmNotifyConfigService notifyConfigService;
    @Autowired
    private BpmTimeoutServiceImpl timeoutService;
    @Autowired
    private BpmTimeoutPolicyService timeoutPolicyService;
    @Autowired
    private BpmTodoIntegrationService todoIntegrationService;
    @Autowired
    private BpmOutboxService outboxService;
    @Autowired
    private BpmIdentityInterfaceService identityInterfaceService;
    @Autowired
    private BpmAgentConfigService agentConfigService;
    @Autowired
    private WorkflowEngine workflowEngine;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeClass
    public static void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        port = server.getAddress().getPort();
        server.createContext("/echo", new HttpHandler() {
            @Override
            public void handle(HttpExchange ex) throws IOException {
                String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                received.add(body);
                authHeaders.add(ex.getRequestHeaders().getFirst("Authorization"));
                respond(ex, 200, "{\"code\":0,\"message\":\"ok\"}");
            }
        });
        server.createContext("/agent", new HttpHandler() {
            @Override
            public void handle(HttpExchange ex) throws IOException {
                agentCalls.incrementAndGet();
                authHeaders.add(ex.getRequestHeaders().getFirst("Authorization"));
                respond(ex, 200, "{\"code\":0,\"data\":{\"agents\":[\"AGENT_A\",\"AGENT_B\"]}}");
            }
        });
        server.createContext("/agent-fail", new HttpHandler() {
            @Override
            public void handle(HttpExchange ex) throws IOException {
                authHeaders.add(ex.getRequestHeaders().getFirst("Authorization"));
                respond(ex, 500, "{\"code\":500,\"message\":\"boom\"}");
            }
        });
        server.createContext("/users/1001", new HttpHandler() {
            @Override
            public void handle(HttpExchange ex) throws IOException {
                respond(ex, 200, "{\"code\":0,\"data\":{\"id\":\"1001\",\"name\":\"张三\",\"deptId\":\"10\"}}");
            }
        });
        server.createContext("/mock-todo/push", new HttpHandler() {
            @Override
            public void handle(HttpExchange ex) throws IOException {
                todoPushCalls.incrementAndGet();
                received.add(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                authHeaders.add(ex.getRequestHeaders().getFirst("Authorization"));
                respond(ex, 200, "{\"code\":0}");
            }
        });
        server.createContext("/mock-todo/complete", new HttpHandler() {
            @Override
            public void handle(HttpExchange ex) throws IOException {
                todoCompleteCalls.incrementAndGet();
                authHeaders.add(ex.getRequestHeaders().getFirst("Authorization"));
                respond(ex, 200, "{\"code\":0}");
            }
        });
        server.start();
    }

    @AfterClass
    public static void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private static void respond(HttpExchange ex, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json;charset=UTF-8");
        ex.sendResponseHeaders(status, bytes.length);
        OutputStream os = ex.getResponseBody();
        os.write(bytes);
        os.close();
    }

    @Test
    public void t01_configCenterScopePrecedenceSecretAuditRollback() {
        Map<String, Object> global = item("GLOBAL", "GLOBAL", "notify.retry.max", "10", "NUMBER", false);
        configCenter.upsert(global, "tester");
        configCenter.upsert(item("SYSTEM", SYS, "notify.retry.max", "20", "NUMBER", false), "tester");
        configCenter.upsert(item("PROCESS", "leave", "notify.retry.max", "30", "NUMBER", false), "tester");
        configCenter.upsert(item("NODE", "userTask1", "notify.retry.max", "40", "NUMBER", false), "tester");
        assertEquals("40", configCenter.getValue("notify.retry.max", SYS, "leave", "userTask1", null));
        assertEquals("30", configCenter.getValue("notify.retry.max", SYS, "leave", null, null));
        assertEquals("20", configCenter.getValue("notify.retry.max", SYS, null, null, null));
        assertEquals("10", configCenter.getValue("notify.retry.max", "OTHER_SYS", "other", null, null));
        configCenter.invalidateCache();
        assertEquals("40", configCenter.getValue("notify.retry.max", SYS, "leave", "userTask1", null));

        // 敏感字段加密脱敏 + 审计 + 回滚
        Map<String, Object> saved = configCenter.upsert(item("SYSTEM", SYS, "agent.external.authToken", "s3cr3t", "SECRET", true), "tester");
        assertEquals("******", saved.get("value"));
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT config_value FROM bpm_config_item WHERE scope_type='SYSTEM' AND scope_key=? AND config_key='agent.external.authToken'", SYS);
        assertTrue(String.valueOf(row.get("config_value")).startsWith("enc:v1:"));
        assertEquals("s3cr3t", configCenter.getValue("agent.external.authToken", SYS, null, null, null));
        Map<String, Object> masked = configCenter.resolveMasked("agent.external.authToken", SYS, null, null);
        assertEquals("******", masked.get("value"));
        Map<String, Object> updated = configCenter.upsert(item("SYSTEM", SYS, "agent.external.authToken", "n3wS3cr3t", "SECRET", true), "tester");
        assertEquals(2, ((Number) updated.get("version")).intValue());
        Map<String, Object> rolled = configCenter.rollback(String.valueOf(updated.get("id")), null, "tester");
        assertEquals("******", rolled.get("value"));
        assertEquals("s3cr3t", configCenter.getValue("agent.external.authToken", SYS, null, null, null));
        List<Map<String, Object>> audits = configCenter.listAudit("agent.external.authToken", "SYSTEM", SYS, 20);
        assertTrue(audits.size() >= 3);
        assertEquals("ROLLBACK", audits.get(0).get("action"));
        // 配置 Key 模糊查询：列表与审计均支持部分 key 匹配（大小写不敏感）
        List<Map<String, Object>> fuzzyItems = configCenter.listItems(null, null, "RETRY.max");
        assertTrue(fuzzyItems.size() >= 4);
        assertTrue(fuzzyItems.stream().anyMatch(r -> "notify.retry.max".equals(r.get("config_key"))));
        List<Map<String, Object>> fuzzyAudits = configCenter.listAudit("retry.max", null, null, 50);
        assertFalse(fuzzyAudits.isEmpty());
        assertTrue(fuzzyAudits.stream().anyMatch(r -> "notify.retry.max".equals(r.get("config_key"))));
        assertTrue(configCenter.cacheStats().containsKey("size"));
    }

    @Test
    public void t02_systemUpdateSecretRotateAndToken() {
        BpmSystemRegisterRequest req = new BpmSystemRegisterRequest();
        req.setSystemCode(SYS + "S");
        req.setSystemName("Q19 系统");
        req.setAllowedScopes("flow:read");
        req.setIpWhitelist("127.0.0.1");
        Map<String, Object> registered = toMap(authService.registerSystem(req, "admin"));
        Object oldHash = jdbcTemplate.queryForObject("SELECT app_secret_hash FROM bpm_system WHERE system_code=?", String.class, SYS + "S");

        BpmSystemRegisterRequest update = new BpmSystemRegisterRequest();
        update.setSystemName("Q19 系统更新");
        update.setAllowedScopes("flow:read,flow:write");
        update.setTokenTtlMinutes(30);
        update.setIpWhitelist("127.0.0.1,10.0.0.0/8");
        Map<String, Object> updated = credentialService.updateSystem(SYS + "S", update, "admin");
        assertEquals("Q19 系统更新", updated.get("systemName"));
        assertEquals("flow:read,flow:write", updated.get("allowedScopes"));
        assertEquals(30, ((Number) updated.get("tokenTtlMinutes")).intValue());
        assertEquals("127.0.0.1,10.0.0.0/8", updated.get("ipWhitelist"));

        Map<String, Object> rotated = credentialService.rotateAppSecret(SYS + "S", "admin");
        assertNotNull(rotated.get("appSecret"));
        assertFalse(registered.get("appSecret").equals(rotated.get("appSecret")));
        Object newHash = jdbcTemplate.queryForObject("SELECT app_secret_hash FROM bpm_system WHERE system_code=?", String.class, SYS + "S");
        assertFalse(oldHash.equals(newHash));

        // IP 白名单匹配与 scope 推导
        assertTrue(BpmAuthIpMatcher.matches("127.0.0.1,10.0.0.0/8", "10.2.3.4"));
        assertFalse(BpmAuthIpMatcher.matches("127.0.0.1,10.0.0.0/8", "192.168.1.1"));
        assertTrue(BpmAuthIpMatcher.matches("*", "1.2.3.4"));
        assertEquals("event:write", BpmAuthInterceptor.requiredScope("/api/v1/events/publish", "POST"));
        assertEquals("definition:read", BpmAuthInterceptor.requiredScope("/api/v1/definitions", "GET"));
        assertEquals("flow:write", BpmAuthInterceptor.requiredScope("/api/v1/flow/tasks/1/submit", "POST"));

        // 限流器
        BpmRateLimiter limiter = new BpmRateLimiter(2);
        assertTrue(limiter.allow(SYS, "tok"));
        assertTrue(limiter.allow(SYS, "tok"));
        assertFalse(limiter.allow(SYS, "tok"));
    }

    @Test
    public void t03_notifyConfigTemplatePolicyAndRetry() {
        Map<String, Object> tpl = new LinkedHashMap<String, Object>();
        tpl.put("systemCode", SYS);
        tpl.put("templateCode", "TODO_NOTIFY");
        tpl.put("name", "待办通知模板");
        tpl.put("channel", "EMAIL");
        tpl.put("titleTemplate", "待办:${taskName}");
        tpl.put("contentTemplate", "请处理 ${taskName}，办理人 ${assignee}，地址 ${processUrl}");
        tpl.put("actionUrlTemplate", "${processUrl}");
        notifyConfigService.saveTemplate(tpl);
        assertTrue(notifyConfigService.templates(SYS).size() >= 1);

        Map<String, Object> policyBody = new LinkedHashMap<String, Object>();
        policyBody.put("systemCode", SYS);
        policyBody.put("channels", Arrays.asList("EMAIL", "DINGTALK"));
        policyBody.put("processUrl", "/task/todo?taskId=${taskId}");
        policyBody.put("retryMax", 2);
        policyBody.put("retryIntervalSeconds", 30);
        Map<String, Object> saved = notifyConfigService.savePolicy(policyBody, "admin");
        assertEquals(Boolean.TRUE, saved.get("savedKeys") instanceof List && ((List<?>) saved.get("savedKeys")).size() == 4);
        Map<String, Object> policy = notifyConfigService.getPolicy(SYS, null, null);
        assertEquals(Arrays.asList("EMAIL", "DINGTALK"), policy.get("channels"));
        assertEquals("/task/todo?taskId=${taskId}", policy.get("processUrl"));
        assertEquals(2, ((Number) policy.get("retryMax")).intValue());
        assertTrue(notifyConfigService.channels().size() >= 2);

        // 手工插入一条失败通知日志并重试（未实现通道 -> FAILED，产生新日志）
        String logId = UUID.randomUUID().toString();
        jdbcTemplate.update("INSERT INTO bpm_notify_log (id, system_code, template_code, channel, target, title, content, biz_id, status, error_message, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                logId, SYS, "TODO_NOTIFY", "UNKNOWN", "u1", "标题", "内容", "biz1", "FAILED", "mock fail", new Date());
        Map<String, Object> retried = notifyConfigService.retryLog(logId);
        assertEquals("FAILED", retried.get("status"));
        assertTrue(String.valueOf(retried.get("errorMessage")).contains("通道未实现"));
        assertTrue(notifyConfigService.logs(SYS, 20).size() >= 2);
    }

    @Test
    public void t04_timeoutPolicyCalendarAndHolidaySync() {
        Map<String, Object> policy = new LinkedHashMap<String, Object>();
        policy.put("systemCode", SYS);
        policy.put("dueHours", 8);
        policy.put("remindEnabled", true);
        policy.put("remindMaxCount", 2);
        policy.put("remindIntervalMinutes", 30);
        policy.put("escalateEnabled", false);
        policy.put("autoPassEnabled", false);
        policy.put("channels", Arrays.asList("EMAIL"));
        Map<String, Object> saved = timeoutPolicyService.savePolicy(policy, "admin");
        @SuppressWarnings("unchecked")
        Map<String, Object> effective = (Map<String, Object>) saved.get("effective");
        assertEquals(8.0, Double.parseDouble(String.valueOf(effective.get("dueHours"))), 0.001);
        assertEquals(Boolean.TRUE, effective.get("remindEnabled"));
        assertEquals(2, ((Number) effective.get("remindMaxCount")).intValue());

        // 节点注册不传 dueHours/开关时应用系统级策略默认值
        BpmTimeoutModels.TaskRegisterRequest treq = new BpmTimeoutModels.TaskRegisterRequest();
        treq.systemCode = SYS;
        treq.taskId = "Q22-TASK-" + SUFFIX;
        treq.assignee = "u1";
        treq.startAt = System.currentTimeMillis();
        BpmTimeoutModels.TaskStateVo state = timeoutService.registerTask(SYS, treq);
        assertNotNull(state.timeoutAt);
        assertTrue(state.timeoutAt > treq.startAt);
        Map<String, Object> timeoutRow = jdbcTemplate.queryForMap(
                "SELECT remind_enabled, remind_max_count, remind_interval_minutes FROM bpm_task_timeout WHERE task_id = ?", treq.taskId);
        assertEquals(1, ((Number) timeoutRow.get("remind_enabled")).intValue());
        assertEquals(2, ((Number) timeoutRow.get("remind_max_count")).intValue());
        assertEquals(30, ((Number) timeoutRow.get("remind_interval_minutes")).intValue());
        timeoutService.completeTask(SYS, treq.taskId);

        Map<String, Object> defaultCal = timeoutPolicyService.ensureDefaultCalendar("admin");
        assertEquals("DEFAULT", defaultCal.get("calendarCode"));
        assertNotNull(defaultCal.get("workdays"));

        Map<String, Object> sync = new LinkedHashMap<String, Object>();
        sync.put("calendarCode", "Q22_CAL_" + SUFFIX);
        sync.put("scope", "GLOBAL");
        sync.put("source", "MANUAL");
        sync.put("holidays", Arrays.asList("2026-10-01", "2026-10-02"));
        sync.put("extraWorkdays", Collections.singletonList("2026-10-10"));
        Map<String, Object> synced = timeoutPolicyService.syncHolidays(sync, "admin");
        assertEquals("MANUAL", synced.get("source"));
        BpmTimeoutModels.CalendarVo cal = timeoutService.getActiveCalendar("Q22_CAL_" + SUFFIX, "GLOBAL");
        assertEquals(Arrays.asList("2026-10-01", "2026-10-02"), cal.holidays);
    }

    @Test
    public void t05_identityInterfacesAndMockContract() {
        List<Map<String, Object>> catalog = identityInterfaceService.catalog();
        assertEquals(5, catalog.size());
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("systemCode", SYS);
        body.put("interfaceCode", "USER_LOOKUP");
        body.put("name", "人员查询");
        body.put("baseUrl", "http://127.0.0.1:" + port);
        body.put("path", "/users/{userId}");
        body.put("httpMethod", "GET");
        body.put("authType", "BEARER");
        body.put("authSecret", "id-token");
        body.put("fieldMappingJson", "{\"userId\":\"id\",\"userName\":\"name\"}");
        Map<String, Object> saved = identityInterfaceService.save(body, "admin");
        assertEquals("******", saved.get("authSecretMasked"));
        Map<String, Object> tested = identityInterfaceService.testConnection(new LinkedHashMap<String, Object>() {{
            put("systemCode", SYS);
            put("interfaceCode", "USER_LOOKUP");
        }});
        assertEquals(Boolean.TRUE, tested.get("success"));
        assertEquals("200", tested.get("statusCode"));
        assertTrue(String.valueOf(tested.get("responseSample")).contains("张三"));

        // 全局默认回退
        Map<String, Object> global = new LinkedHashMap<String, Object>();
        global.put("systemCode", "GLOBAL");
        global.put("interfaceCode", "ROLE_USERS");
        global.put("baseUrl", "http://127.0.0.1:" + port);
        global.put("path", "/mock/roles/{roleId}/users");
        global.put("httpMethod", "GET");
        identityInterfaceService.save(global, "admin");
        Map<String, Object> eff = identityInterfaceService.effective("NO_SUCH_SYS", "ROLE_USERS");
        assertNotNull(eff);
        assertEquals("GLOBAL", eff.get("systemCode"));

        // 非法字段映射
        try {
            Map<String, Object> bad = new LinkedHashMap<String, Object>(body);
            bad.put("fieldMappingJson", "{not-json");
            identityInterfaceService.save(bad, "admin");
            throw new AssertionError("应拒绝非法字段映射");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("fieldMappingJson"));
        }
    }

    @Test
    public void t06_agentConfigExternalQueryCacheFallbackAndAudit() {
        Map<String, Object> cfg = new LinkedHashMap<String, Object>();
        cfg.put("systemCode", SYS);
        cfg.put("enabled", true);
        cfg.put("endpoint", "http://127.0.0.1:" + port + "/agent");
        cfg.put("authType", "BEARER");
        cfg.put("authToken", "agent-token");
        cfg.put("timeoutMs", 2000);
        cfg.put("cacheTtlSeconds", 60);
        cfg.put("fallback", "KEEP_ASSIGNEE");
        Map<String, Object> saved = agentConfigService.saveConfig(cfg, "admin");
        assertEquals("******", ((Map<?, ?>) saved.get("effective")).get("authTokenMasked"));

        Map<String, Object> first = agentConfigService.queryAgents(SYS, null, "T1", "zhangsan");
        assertEquals("EXTERNAL", first.get("source"));
        assertEquals(Arrays.asList("AGENT_A", "AGENT_B"), first.get("agents"));
        assertEquals("Bearer agent-token", authHeaders.get(authHeaders.size() - 1));
        int callsAfterFirst = agentCalls.get();
        Map<String, Object> second = agentConfigService.queryAgents(SYS, null, "T1", "zhangsan");
        assertEquals("CACHE", second.get("source"));
        assertEquals(callsAfterFirst, agentCalls.get());

        // 远端 500 时降级保持原办理人
        Map<String, Object> badCfg = new LinkedHashMap<String, Object>();
        badCfg.put("systemCode", SYS);
        badCfg.put("enabled", true);
        badCfg.put("endpoint", "http://127.0.0.1:" + port + "/agent-fail");
        badCfg.put("timeoutMs", 2000);
        badCfg.put("cacheTtlSeconds", 0);
        badCfg.put("fallback", "KEEP_ASSIGNEE");
        agentConfigService.saveConfig(badCfg, "admin");
        Map<String, Object> fallback = agentConfigService.queryAgents(SYS, null, "T2", "lisi");
        assertEquals(Boolean.TRUE, fallback.get("fallback"));
        assertEquals("FALLBACK", fallback.get("source"));
        assertEquals(Collections.singletonList("lisi"), fallback.get("agents"));
        assertTrue(agentConfigService.audit(SYS, 20).size() >= 2);
    }

    @Test
    public void t07_unifiedTodoConfigOutboxAndFlowableListener() {
        Map<String, Object> cfg = new LinkedHashMap<String, Object>();
        cfg.put("systemCode", SYS);
        cfg.put("pushUrl", "http://127.0.0.1:" + port + "/mock-todo/push");
        cfg.put("completeUrl", "http://127.0.0.1:" + port + "/mock-todo/complete");
        cfg.put("authType", "BEARER");
        cfg.put("authToken", "todo-token");
        cfg.put("timeoutMs", 2000);
        cfg.put("maxRetry", 3);
        cfg.put("enabled", true);
        todoIntegrationService.saveConfig(cfg, "admin");
        Map<String, Object> config = todoIntegrationService.getConfig(SYS, null);
        assertEquals(Boolean.TRUE, config.get("enabled"));
        assertEquals("******", config.get("authTokenMasked"));

        Map<String, Object> test = todoIntegrationService.publishTestEvent(new LinkedHashMap<String, Object>() {{
            put("systemCode", SYS);
            put("taskId", "T-TEST-" + SUFFIX);
        }});
        assertNotNull(test.get("event"));
        assertEquals(1, todoPushCalls.get());
        assertTrue(authHeaders.contains("Bearer todo-token"));

        // 幂等：同 taskId 再发布不新增事件
        Map<String, Object> again = todoIntegrationService.publishTestEvent(new LinkedHashMap<String, Object>() {{
            put("systemCode", SYS);
            put("taskId", "T-TEST-" + SUFFIX);
        }});
        assertEquals(String.valueOf(test.get("event").getClass()), String.valueOf(again.get("event").getClass()));
        Map<String, Object> monitor = todoIntegrationService.monitor(SYS);
        assertTrue(((Number) monitor.get("outbox_SUCCESS")).intValue() >= 1);

        // Flowable TASK_CREATED / TASK_COMPLETED 监听 → Outbox → 投递
        String key = "q23_" + SUFFIX;
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<bpmn:definitions xmlns:bpmn=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" "
                + "xmlns:flowable=\"http://flowable.org/bpmn\" id=\"Defs_Q23\" targetNamespace=\"http://bpmn.io/schema/bpmn\">\n"
                + "  <bpmn:process id=\"" + key + "\" name=\"Q23 待办事件\" isExecutable=\"true\">\n"
                + "    <bpmn:startEvent id=\"start\" name=\"开始\"/>\n"
                + "    <bpmn:userTask id=\"approve\" name=\"审批\" flowable:assignee=\"zhangsan\"/>\n"
                + "    <bpmn:endEvent id=\"end\" name=\"结束\"/>\n"
                + "    <bpmn:sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"approve\"/>\n"
                + "    <bpmn:sequenceFlow id=\"f2\" sourceRef=\"approve\" targetRef=\"end\"/>\n"
                + "  </bpmn:process>\n"
                + "</bpmn:definitions>";
        WorkflowEngine.DeploymentInfo dep = workflowEngine.deploy("q23-test", key + ".bpmn20.xml", xml);
        try {
            WorkflowEngine.ProcessInstanceInfo inst = workflowEngine.startProcessByKey(key, "BIZ-Q23-" + SUFFIX,
                    new LinkedHashMap<String, Object>() {{
                        put("systemCode", SYS);
                    }});
            List<WorkflowEngine.TaskInfo> tasks = workflowEngine.listActiveTasks(inst.id());
            assertEquals(1, tasks.size());
            todoIntegrationService.dispatchNow();
            assertTrue(todoPushCalls.get() >= 2);
            workflowEngine.completeTask(tasks.get(0).id(), new LinkedHashMap<String, Object>());
            todoIntegrationService.dispatchNow();
            assertTrue(todoCompleteCalls.get() >= 1);
            List<Map<String, Object>> events = todoIntegrationService.taskEvents(SYS, null, 20);
            assertTrue(events.size() >= 2);
            boolean hasCreated = false;
            boolean hasCompleted = false;
            for (Map<String, Object> e : events) {
                if ("TASK_CREATED".equals(e.get("event_type"))) {
                    hasCreated = true;
                }
                if ("TASK_COMPLETED".equals(e.get("event_type"))) {
                    hasCompleted = true;
                }
            }
            assertTrue(hasCreated && hasCompleted);
        } finally {
            workflowEngine.deleteDeployment(dep.deploymentId(), true);
        }
    }

    private static Map<String, Object> item(String scopeType, String scopeKey, String key, String value,
                                            String valueType, boolean secret) {
        Map<String, Object> item = new LinkedHashMap<String, Object>();
        item.put("scopeType", scopeType);
        item.put("scopeKey", scopeKey);
        item.put("configKey", key);
        item.put("value", value);
        item.put("valueType", valueType);
        item.put("secret", secret);
        item.put("enabled", true);
        return item;
    }

    private static Map<String, Object> toMap(Object o) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        if (o == null) {
            return out;
        }
        if (o instanceof Map) {
            for (Map.Entry<?, ?> e : ((Map<?, ?>) o).entrySet()) {
                out.put(String.valueOf(e.getKey()), e.getValue());
            }
            return out;
        }
        try {
            for (java.lang.reflect.Field f : o.getClass().getDeclaredFields()) {
                f.setAccessible(true);
                out.put(f.getName(), f.get(o));
            }
        } catch (Exception ignored) {
            // ignore
        }
        return out;
    }
}