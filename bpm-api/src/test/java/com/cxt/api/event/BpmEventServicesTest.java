package com.cxt.api.event;

import com.cxt.api.support.InMemoryBpmEventMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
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
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * B-05 事件 / Webhook / 通知分发测试。
 */
public class BpmEventServicesTest {
    private InMemoryBpmEventMapper mapper;
    private BpmExternalCallLogger callLogger;
    private BpmWebhookDispatcher dispatcher;
    private BpmOutboxService outboxService;
    private HttpServer server;
    private String baseUrl;
    private final AtomicInteger status = new AtomicInteger(200);
    private final AtomicInteger hits = new AtomicInteger(0);
    private final AtomicReference<String> lastBody = new AtomicReference<String>();
    private final AtomicReference<Map<String, String>> lastHeaders = new AtomicReference<Map<String, String>>();

    @Before
    public void setUp() throws Exception {
        mapper = new InMemoryBpmEventMapper();
        callLogger = new BpmExternalCallLogger(mapper);
        dispatcher = new BpmWebhookDispatcher(mapper, callLogger);
        outboxService = new BpmOutboxService(mapper, dispatcher);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/hook", new HttpHandler() {
            @Override
            public void handle(HttpExchange exchange) {
                try {
                    hits.incrementAndGet();
                    lastBody.set(read(exchange.getRequestBody()));
                    Map<String, String> h = new LinkedHashMap<String, String>();
                    h.put("eventId", exchange.getRequestHeaders().getFirst(BpmWebhookSigner.HEADER_EVENT_ID));
                    h.put("eventType", exchange.getRequestHeaders().getFirst(BpmWebhookSigner.HEADER_EVENT_TYPE));
                    h.put("timestamp", exchange.getRequestHeaders().getFirst(BpmWebhookSigner.HEADER_TIMESTAMP));
                    h.put("nonce", exchange.getRequestHeaders().getFirst(BpmWebhookSigner.HEADER_NONCE));
                    h.put("signature", exchange.getRequestHeaders().getFirst(BpmWebhookSigner.HEADER_SIGNATURE));
                    lastHeaders.set(h);
                    byte[] resp = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(status.get(), resp.length);
                    OutputStream os = exchange.getResponseBody();
                    os.write(resp);
                    os.close();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/hook";
    }

    @After
    public void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private static String read(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[512];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        in.close();
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    @Test
    public void dingTalkSignedUrlAppendsTimestampAndSign() throws Exception {
        String base = "https://oapi.dingtalk.com/robot/send?access_token=abc";
        Assert.assertEquals(base, DingTalkBpmNotificationChannel.signedUrl(base, "", 1700000000000L));
        String signed = DingTalkBpmNotificationChannel.signedUrl(base, "SEC-test", 1700000000000L);
        Assert.assertTrue(signed.startsWith(base + "&timestamp=1700000000000&sign="));
        String plain = DingTalkBpmNotificationChannel.signedUrl("https://example.com/hook", "SEC-test", 1700000000000L);
        Assert.assertTrue(plain.startsWith("https://example.com/hook?timestamp=1700000000000&sign="));
    }

    @Test
    public void signerProducesVerifiableSignature() {
        String sig = BpmWebhookSigner.sign("secret", "1700000000", "n1", "{\"a\":1}");
        Assert.assertEquals(64, sig.length());
        Assert.assertTrue(BpmWebhookSigner.verify("secret", "1700000000", "n1", "{\"a\":1}", sig,
                1700000000L, 300L));
        Assert.assertFalse(BpmWebhookSigner.verify("other", "1700000000", "n1", "{\"a\":1}", sig,
                1700000000L, 300L));
        Assert.assertFalse(BpmWebhookSigner.verify("secret", "1700000000", "n1", "{\"a\":1}", sig,
                1700001000L, 300L));
        Assert.assertNotEquals(BpmWebhookSigner.sign("secret", "1700000000", "n2", "{\"a\":1}"), sig);
    }

    @Test
    public void publishIsIdempotentAndValidates() {
        Map<String, Object> first = outboxService.publish("S1", "task.completed", "task", "T1",
                Collections.singletonMap("taskId", "T1"), "IDEM-1", 3);
        Map<String, Object> second = outboxService.publish("S1", "task.completed", "task", "T1",
                Collections.singletonMap("taskId", "T2"), "IDEM-1", 3);
        Assert.assertEquals(first.get("id"), second.get("id"));
        Assert.assertEquals(1, mapper.outbox.size());
        Assert.assertEquals("PENDING", first.get("status"));
        try {
            outboxService.publish("S1", "", "task", "T1", null, "K2", 3);
            Assert.fail("事件类型为空应报错");
        } catch (IllegalArgumentException e) {
            Assert.assertTrue(e.getMessage().contains("eventType"));
        }
        try {
            outboxService.saveSubscription(new LinkedHashMap<String, Object>());
            Assert.fail("缺少订阅字段应报错");
        } catch (IllegalArgumentException e) {
            Assert.assertTrue(e.getMessage().contains("systemCode"));
        }
    }

    @Test
    public void webhookDispatchSignsAndSucceeds() {
        Map<String, Object> subReq = new LinkedHashMap<String, Object>();
        subReq.put("systemCode", "S1");
        subReq.put("name", "业务回调");
        subReq.put("url", baseUrl);
        subReq.put("secret", "sec-1");
        subReq.put("events", "task.*".equals("x") ? "x" : "*");
        subReq.put("maxRetry", 3);
        outboxService.saveSubscription(subReq);
        outboxService.publish("S1", "task.completed", "task", "T1",
                Collections.singletonMap("taskId", "T1"), "EV-1", 3);
        Date now = new Date();
        Map<String, Object> summary = outboxService.dispatch(now.getTime(), 50);
        Assert.assertEquals(1, summary.get("events"));
        Assert.assertEquals(1, summary.get("deliveries"));
        Map<String, Object> event = mapper.selectOutboxByIdem("EV-1");
        Assert.assertEquals("SUCCESS", event.get("status"));
        Assert.assertEquals(1, mapper.deliveries.size());
        Map<String, Object> d = mapper.deliveries.values().iterator().next();
        Assert.assertEquals("SUCCESS", d.get("status"));
        Assert.assertEquals(1, d.get("attempt_count"));
        Assert.assertEquals("200", d.get("last_status_code"));
        Assert.assertEquals(1, hits.get());
        Assert.assertTrue(lastBody.get().contains("T1"));
        Map<String, String> h = lastHeaders.get();
        Assert.assertEquals("task.completed", h.get("eventType"));
        Assert.assertEquals(event.get("id"), h.get("eventId"));
        Assert.assertTrue(BpmWebhookSigner.verify("sec-1", h.get("timestamp"), h.get("nonce"),
                lastBody.get(), h.get("signature"), now.getTime() / 1000L, 300L));
        Assert.assertEquals(1, callLogger.snapshotMetrics().get("S1.WEBHOOK.success").longValue());
    }

    @Test
    public void webhookRetriesThenDeadAndManualReplay() {
        status.set(500);
        Map<String, Object> subReq = new LinkedHashMap<String, Object>();
        subReq.put("systemCode", "S1");
        subReq.put("name", "失败回调");
        subReq.put("url", baseUrl);
        subReq.put("secret", "sec-2");
        subReq.put("maxRetry", 2);
        subReq.put("timeoutMs", 2000);
        outboxService.saveSubscription(subReq);
        Map<String, Object> ev = outboxService.publish("S1", "task.dead", "task", "T2",
                Collections.singletonMap("taskId", "T2"), "EV-2", 3);

        long t0 = System.currentTimeMillis();
        outboxService.dispatch(t0, 50);
        Assert.assertEquals(1, hits.get());
        Map<String, Object> d = mapper.deliveries.values().iterator().next();
        Assert.assertEquals("PENDING", d.get("status"));
        Assert.assertEquals(1, d.get("attempt_count"));
        Assert.assertEquals(t0 + 60000L, ((Date) d.get("next_retry_at")).getTime());

        // 退避未到不重试
        outboxService.dispatch(t0 + 30000L, 50);
        Assert.assertEquals(1, hits.get());

        // 第二次失败达到 maxRetry -> DEAD
        outboxService.dispatch(t0 + 120000L, 50);
        Assert.assertEquals(2, hits.get());
        d = mapper.deliveries.values().iterator().next();
        Assert.assertEquals("DEAD", d.get("status"));
        Assert.assertEquals(2, d.get("attempt_count"));
        Assert.assertEquals(2, callLogger.snapshotMetrics().get("S1.WEBHOOK.failure").longValue());

        // 人工重放事件 + 服务端恢复，成功
        Assert.assertTrue(outboxService.replayEvent((String) ev.get("id")));
        status.set(200);
        outboxService.dispatch(t0 + 180000L, 50);
        Assert.assertEquals(3, hits.get());
        d = mapper.deliveries.values().iterator().next();
        Assert.assertEquals("SUCCESS", d.get("status"));
        Assert.assertEquals("SUCCESS", mapper.selectOutboxById((String) ev.get("id")).get("status"));
    }

    @Test
    public void eventWithoutSubscriptionMarksSuccess() {
        outboxService.publish("S1", "task.nosub", "task", "T3", "{}", "EV-3", 1);
        Map<String, Object> summary = outboxService.dispatch(new Date().getTime(), 10);
        Assert.assertEquals(1, summary.get("events"));
        Assert.assertEquals(0, summary.get("deliveries"));
        Assert.assertEquals("SUCCESS", mapper.selectOutboxByIdem("EV-3").get("status"));
    }

    @SuppressWarnings("unchecked")
    @Test
    public void notifyRendersTemplateAndDispatchesByChannel() {
        RecordingChannel email = new RecordingChannel("EMAIL");
        RecordingChannel ding = new RecordingChannel("DINGTALK");
        List<BpmNotificationChannel> channels = new ArrayList<BpmNotificationChannel>();
        channels.add(email);
        channels.add(ding);
        BpmNotifyServiceImpl notify = new BpmNotifyServiceImpl(mapper, channels);

        Map<String, Object> t = new LinkedHashMap<String, Object>();
        t.put("systemCode", "S1");
        t.put("templateCode", "TIMEOUT_REMIND");
        t.put("name", "超时提醒");
        t.put("channel", "email");
        t.put("titleTemplate", "待办超时：${nodeName}");
        t.put("contentTemplate", "${user} 您好，任务 ${taskId} 已超时");
        t.put("actionUrlTemplate", "https://bpm.example/task/${taskId}");
        Map<String, Object> saved = notify.saveTemplate(t);
        Assert.assertEquals("EMAIL", saved.get("channel"));

        Map<String, Object> vars = new LinkedHashMap<String, Object>();
        vars.put("nodeName", "经理审批");
        vars.put("user", "张三");
        vars.put("taskId", "T9");
        Map<String, Object> res = notify.send("S1", "TIMEOUT_REMIND", "EMAIL", "zhangsan@example.com", "T9", vars);
        Assert.assertEquals("SUCCESS", res.get("status"));
        Assert.assertEquals("待办超时：经理审批", res.get("title"));
        Assert.assertEquals("张三 您好，任务 T9 已超时", res.get("content"));
        Assert.assertEquals("https://bpm.example/task/T9", res.get("actionUrl"));
        Assert.assertEquals(1, email.sent.size());
        Assert.assertEquals("zhangsan@example.com", email.sent.get(0).target);
        Assert.assertEquals(1, mapper.notifyLogs.size());
        Assert.assertEquals("SUCCESS", mapper.notifyLogs.get(0).get("status"));

        // 全局模板回退 + DINGDING 别名
        Map<String, Object> g = new LinkedHashMap<String, Object>();
        g.put("systemCode", "GLOBAL");
        g.put("templateCode", "TODO_NOTIFY");
        g.put("channel", "DINGTALK");
        g.put("titleTemplate", "通知");
        g.put("contentTemplate", "节点 ${nodeName}");
        notify.saveTemplate(g);
        Map<String, Object> r2 = notify.send("S2", "TODO_NOTIFY", "DINGDING", "https://hook", "B1", vars);
        Assert.assertEquals("SUCCESS", r2.get("status"));
        Assert.assertEquals("DINGTALK", r2.get("channel"));
        Assert.assertEquals(1, ding.sent.size());

        // 模板不存在 SKIPPED；通道不存在 FAILED；停用模板 SKIPPED
        Assert.assertEquals("SKIPPED", notify.send("S1", "NONE", "EMAIL", "a@b.c", "B2", vars).get("status"));
        Assert.assertEquals("FAILED", notify.send("S1", "TIMEOUT_REMIND", "SMS", "13800000000", "B3", vars).get("status"));
        t.put("enabled", Boolean.FALSE);
        notify.saveTemplate(t);
        Assert.assertEquals("SKIPPED", notify.send("S1", "TIMEOUT_REMIND", "EMAIL", "a@b.c", "B4", vars).get("status"));
        Assert.assertEquals(5, mapper.notifyLogs.size());
    }

    @Test(expected = IllegalArgumentException.class)
    public void saveTemplateRejectsUnsupportedTemplateCode() {
        BpmNotifyServiceImpl notify = new BpmNotifyServiceImpl(mapper, new ArrayList<BpmNotificationChannel>());
        Map<String, Object> t = new LinkedHashMap<String, Object>();
        t.put("systemCode", "S1");
        t.put("templateCode", "TASK_TIMEOUT");
        t.put("channel", "EMAIL");
        t.put("contentTemplate", "非法模板");
        notify.saveTemplate(t);
    }

    @Test
    public void dingTalkChannelPostsJsonAndLogsExternalCall() throws Exception {
        DingTalkBpmNotificationChannel channel = new DingTalkBpmNotificationChannel(callLogger);
        BpmRenderedNotification n = new BpmRenderedNotification();
        n.systemCode = "S1";
        n.templateCode = "TP";
        n.title = "待办提醒";
        n.content = "请处理";
        n.actionUrl = "https://bpm.example/task/1";
        n.target = baseUrl;
        channel.send(n);
        Assert.assertEquals(1, hits.get());
        Assert.assertTrue(lastBody.get().contains("\"msgtype\":\"text\""));
        Assert.assertTrue(lastBody.get().contains("待办提醒"));
        Assert.assertTrue(lastBody.get().contains("https://bpm.example/task/1"));
        Assert.assertEquals(1, callLogger.snapshotMetrics().get("S1.DINGTALK.success").longValue());
        // 默认 webhook 未配置且 target 非 URL 时报错并记失败
        n.target = "not-a-url";
        try {
            channel.send(n);
            Assert.fail("未配置默认 webhook 应失败");
        } catch (IllegalArgumentException e) {
            Assert.assertTrue(e.getMessage().contains("webhook"));
        }
    }

    static class RecordingChannel implements BpmNotificationChannel {
        final String name;
        final List<BpmRenderedNotification> sent = new ArrayList<BpmRenderedNotification>();

        RecordingChannel(String name) {
            this.name = name;
        }

        @Override
        public String channel() {
            return name;
        }

        @Override
        public void send(BpmRenderedNotification notification) {
            sent.add(notification);
        }
    }
}

