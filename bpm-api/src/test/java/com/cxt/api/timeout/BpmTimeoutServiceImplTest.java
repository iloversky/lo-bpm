package com.cxt.api.timeout;

import com.cxt.api.identity.BpmIdentityModels;
import com.cxt.api.identity.BpmParticipantResolver;
import com.cxt.api.identity.ParticipantResolveRequest;
import com.cxt.api.identity.ParticipantResolveResult;
import com.cxt.api.support.InMemoryBpmTimeoutMapper;
import com.cxt.api.support.RecordingBpmAuditService;
import com.cxt.entity.BpmTaskTimeout;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;

/**
 * B-04 超时引擎服务测试：日历版本快照、提醒次数间隔、升级、自动通过、租约。
 */
public class BpmTimeoutServiceImplTest {
    private InMemoryBpmTimeoutMapper mapper;
    private BpmTimeoutServiceImpl service;
    private FakeGateway gateway;
    private FakeResolver resolver;
    private RecordingNotifier notifier;
    private RecordingBpmAuditService audit;

    @Before
    public void setUp() {
        mapper = new InMemoryBpmTimeoutMapper();
        gateway = new FakeGateway();
        resolver = new FakeResolver();
        notifier = new RecordingNotifier();
        audit = new RecordingBpmAuditService();
        service = new BpmTimeoutServiceImpl(mapper, gateway, resolver, audit,
                new ArrayList<BpmTimeoutNotifier>(Collections.singletonList(notifier)));
    }

    private static Date at(int month, int day, int hour, int minute, int second) {
        return Date.from(LocalDateTime.of(2026, month, day, hour, minute, second)
                .atZone(ZoneId.systemDefault()).toInstant());
    }

    private BpmTimeoutModels.TaskRegisterRequest req(String taskId) {
        BpmTimeoutModels.TaskRegisterRequest r = new BpmTimeoutModels.TaskRegisterRequest();
        r.taskId = taskId;
        r.procInstId = "PI-1";
        r.nodeId = "userTask1";
        r.nodeName = "经理审批";
        r.assignee = "ZHANGSAN";
        r.dueHours = 24D;
        r.startAt = at(10, 5, 9, 0, 0).getTime();
        return r;
    }

    @Test
    public void calendarVersionSnapshotKeepsOldTaskDeadline() {
        BpmTimeoutModels.CalendarSaveRequest v1 = new BpmTimeoutModels.CalendarSaveRequest();
        v1.calendarCode = "CN_STD";
        v1.name = "中国标准日历";
        v1.holidays = Arrays.asList("2026-10-06");
        BpmTimeoutModels.CalendarVo savedV1 = service.saveCalendar(v1, "ADMIN");
        Assert.assertEquals(Integer.valueOf(1), savedV1.version);

        BpmTimeoutModels.TaskRegisterRequest r1 = req("T1");
        r1.calendarCode = "CN_STD";
        BpmTimeoutModels.TaskStateVo t1 = service.registerTask("S1", r1);
        Assert.assertEquals(Integer.valueOf(1), t1.calendarVersion);
        Assert.assertEquals(at(10, 8, 18, 0, 0).getTime(), t1.timeoutAt.longValue());

        BpmTimeoutModels.CalendarSaveRequest v2 = new BpmTimeoutModels.CalendarSaveRequest();
        v2.calendarCode = "CN_STD";
        v2.name = "中国标准日历-无节假日";
        BpmTimeoutModels.CalendarVo savedV2 = service.saveCalendar(v2, "ADMIN");
        Assert.assertEquals(Integer.valueOf(2), savedV2.version);

        BpmTimeoutModels.TaskRegisterRequest r2 = req("T2");
        r2.calendarCode = "CN_STD";
        BpmTimeoutModels.TaskStateVo t2 = service.registerTask("S1", r2);
        Assert.assertEquals(Integer.valueOf(2), t2.calendarVersion);
        Assert.assertEquals(at(10, 7, 18, 0, 0).getTime(), t2.timeoutAt.longValue());

        BpmTimeoutModels.TaskStateVo t1Again = service.getTaskState("S1", "T1");
        Assert.assertEquals(Integer.valueOf(1), t1Again.calendarVersion);
        Assert.assertEquals(at(10, 8, 18, 0, 0).getTime(), t1Again.timeoutAt.longValue());
        Assert.assertEquals("ARCHIVED", mapper.calendars.get(0).getStatus());
        Assert.assertEquals("ACTIVE", mapper.calendars.get(1).getStatus());
    }

    @Test
    public void registerIsIdempotentAndValidatesDueExpression() {
        BpmTimeoutModels.TaskRegisterRequest r = req("T3");
        r.dueHours = null;
        r.dueExpression = "+3d";
        BpmTimeoutModels.TaskStateVo first = service.registerTask("S1", r);
        Assert.assertEquals(at(10, 7, 18, 0, 0).getTime(), first.timeoutAt.longValue());
        r.dueHours = 1D;
        r.dueExpression = null;
        BpmTimeoutModels.TaskStateVo second = service.registerTask("S1", r);
        Assert.assertEquals(first.timeoutAt, second.timeoutAt);
        Assert.assertEquals(1, mapper.tasks.size());

        BpmTimeoutModels.TaskRegisterRequest bad = req("T4");
        bad.dueHours = null;
        bad.dueExpression = "abc";
        try {
            service.registerTask("S1", bad);
            Assert.fail("预期到期表达式非法");
        } catch (IllegalArgumentException e) {
            Assert.assertTrue(e.getMessage().contains("dueHours"));
        }
    }

    @Test
    public void reminderHonorsMaxCountAndInterval() {
        BpmTimeoutModels.TaskRegisterRequest r = req("R1");
        r.dueHours = 1D; // 周一 09:00 -> 10:00
        r.remindEnabled = Boolean.TRUE;
        r.remindMaxCount = 2;
        r.remindIntervalMinutes = 60;
        BpmTimeoutModels.TaskStateVo state = service.registerTask("S1", r);
        Assert.assertEquals(at(10, 5, 10, 0, 0).getTime(), state.timeoutAt.longValue());

        Date due = at(10, 5, 10, 0, 1);
        BpmTimeoutModels.ScanResult s1 = service.scan(scanReq(due));
        Assert.assertEquals(1, s1.scanned);
        Assert.assertEquals(1, s1.reminded);
        Assert.assertEquals(1, notifier.sent.size());
        Assert.assertEquals("REMIND", notifier.sent.get(0).eventType);
        Assert.assertEquals(1, notifier.sent.get(0).round);
        Assert.assertEquals(1, audit.count("TASK_TIMEOUT_REMIND", "SUCCESS"));
        BpmTaskTimeout stored = mapper.tasks.get("R1");
        Assert.assertEquals(Integer.valueOf(1), stored.getRemindCount());
        Assert.assertEquals(due.getTime() + 60 * 60000L, stored.getNextActionAt().getTime());

        // 间隔未到不重复提醒
        BpmTimeoutModels.ScanResult early = service.scan(scanReq(at(10, 5, 10, 30, 0)));
        Assert.assertEquals(0, early.scanned);
        Assert.assertEquals(1, notifier.sent.size());

        // 第二轮提醒后结束，不再命中
        BpmTimeoutModels.ScanResult s2 = service.scan(scanReq(at(10, 5, 11, 1, 0)));
        Assert.assertEquals(1, s2.reminded);
        Assert.assertEquals(2, notifier.sent.size());
        Assert.assertEquals(2, notifier.sent.get(1).round);
        BpmTimeoutModels.ScanResult s3 = service.scan(scanReq(at(10, 5, 15, 0, 0)));
        Assert.assertEquals(0, s3.scanned);
        Assert.assertEquals(2, notifier.sent.size());
        Assert.assertEquals(2, mapper.events.size());
    }

    @Test
    public void completedTaskIsNotScanned() {
        BpmTimeoutModels.TaskRegisterRequest r = req("C1");
        r.dueHours = 1D;
        r.remindEnabled = Boolean.TRUE;
        r.remindMaxCount = 1;
        service.registerTask("S1", r);
        BpmTimeoutModels.TaskStateVo done = service.completeTask("S1", "C1");
        Assert.assertEquals("COMPLETED", done.status);
        BpmTimeoutModels.ScanResult res = service.scan(scanReq(at(10, 5, 12, 0, 0)));
        Assert.assertEquals(0, res.scanned);
        Assert.assertEquals(0, notifier.sent.size());
        // 幂等重试
        Assert.assertEquals("COMPLETED", service.completeTask("S1", "C1").status);
    }

    @Test
    public void escalationResolvesLeaderAndNotifiesOnce() {
        resolver.leaders = Collections.singletonList("BOSS");
        BpmTimeoutModels.TaskRegisterRequest r = req("E1");
        r.dueHours = 1D;
        r.escalateEnabled = Boolean.TRUE;
        service.registerTask("S1", r);

        BpmTimeoutModels.ScanResult res = service.scan(scanReq(at(10, 5, 10, 0, 1)));
        Assert.assertEquals(1, res.escalated);
        Assert.assertEquals(1, notifier.sent.size());
        Assert.assertEquals("ESCALATE", notifier.sent.get(0).eventType);
        Assert.assertEquals("BOSS", notifier.sent.get(0).targetUser);
        Assert.assertEquals(1, gateway.escalatedTargets.size());
        Assert.assertEquals("BOSS", gateway.escalatedTargets.get(0));
        Assert.assertEquals("deptLeader:ZHANGSAN", resolver.lastExpression);
        Assert.assertEquals(1, audit.count("TASK_TIMEOUT_ESCALATE", "SUCCESS"));

        BpmTimeoutModels.ScanResult res2 = service.scan(scanReq(at(10, 5, 12, 0, 0)));
        Assert.assertEquals(0, res2.scanned);
        Assert.assertEquals(1, notifier.sent.size());
    }

    @Test
    public void autoPassSuccessIsIdempotentAndAudited() {
        BpmTimeoutModels.TaskRegisterRequest r = req("A1");
        r.dueHours = 1D;
        r.autoPassEnabled = Boolean.TRUE;
        service.registerTask("S1", r);

        BpmTimeoutModels.ScanResult res = service.scan(scanReq(at(10, 5, 10, 0, 1)));
        Assert.assertEquals(1, res.autoPassed);
        Assert.assertEquals("AUTO_PASSED", mapper.tasks.get("A1").getStatus());
        Assert.assertEquals(1, gateway.autoPassCalls);
        Assert.assertEquals(1, notifier.sent.size());
        Assert.assertEquals("AUTO_PASS", notifier.sent.get(0).eventType);
        Assert.assertEquals(1, audit.count("TASK_TIMEOUT_AUTO_PASS", "SUCCESS"));

        BpmTimeoutModels.ScanResult res2 = service.scan(scanReq(at(10, 5, 11, 0, 0)));
        Assert.assertEquals(0, res2.scanned);
        Assert.assertEquals(1, gateway.autoPassCalls);
        Assert.assertEquals(1, mapper.events.size());
    }

    @Test
    public void autoPassFailureRetriesAfterInterval() {
        gateway.autoPassResult = false;
        BpmTimeoutModels.TaskRegisterRequest r = req("A2");
        r.dueHours = 1D;
        r.autoPassEnabled = Boolean.TRUE;
        r.remindIntervalMinutes = 10;
        service.registerTask("S1", r);

        Date due = at(10, 5, 10, 0, 1);
        BpmTimeoutModels.ScanResult fail = service.scan(scanReq(due));
        Assert.assertEquals(1, fail.autoPassFailed);
        Assert.assertEquals("ACTIVE", mapper.tasks.get("A2").getStatus());
        Assert.assertEquals(1, audit.count("TASK_TIMEOUT_AUTO_PASS", "ERROR"));
        // 失败事件不阻断重试
        BpmTimeoutModels.ScanResult tooEarly = service.scan(scanReq(at(10, 5, 10, 9, 0)));
        Assert.assertEquals(0, tooEarly.scanned);

        gateway.autoPassResult = true;
        BpmTimeoutModels.ScanResult ok = service.scan(scanReq(at(10, 5, 10, 10, 2)));
        Assert.assertEquals(1, ok.autoPassed);
        Assert.assertEquals("AUTO_PASSED", mapper.tasks.get("A2").getStatus());
        Assert.assertEquals(2, gateway.autoPassCalls);
    }

    @Test
    public void leasePreventsConcurrentScanAndExpires() {
        Date t0 = at(10, 5, 9, 0, 0);
        Assert.assertTrue(service.tryAcquireLease("timeout-scan", "node-1", t0));
        Assert.assertFalse(service.tryAcquireLease("timeout-scan", "node-2", new Date(t0.getTime() + 1000)));

        BpmTimeoutModels.ScanResult skipped = service.scan(scanReq(new Date(t0.getTime() + 2000)));
        Assert.assertTrue(skipped.skipped);
        Assert.assertEquals(0, skipped.scanned);

        Date expired = new Date(t0.getTime() + 61000);
        Assert.assertTrue(service.tryAcquireLease("timeout-scan", "node-2", expired));
        service.releaseLease("timeout-scan", "node-2", expired);
        Assert.assertTrue(service.tryAcquireLease("timeout-scan", "node-3", new Date(expired.getTime() + 1)));
    }

    @Test
    public void tenantIsolationOnCompleteAndState() {
        service.registerTask("S1", req("ISO1"));
        try {
            service.completeTask("S2", "ISO1");
            Assert.fail("跨租户应被拒绝");
        } catch (IllegalArgumentException e) {
            Assert.assertTrue(e.getMessage().contains("无权"));
        }
        try {
            service.getTaskState("S2", "ISO1");
            Assert.fail("跨租户查询应被拒绝");
        } catch (IllegalArgumentException e) {
            Assert.assertTrue(e.getMessage().contains("无权"));
        }
    }

    @Test
    public void calendarValidationRejectsBadInput() {
        BpmTimeoutModels.CalendarSaveRequest r = new BpmTimeoutModels.CalendarSaveRequest();
        r.calendarCode = "BAD";
        r.morningStart = "12:00";
        r.morningEnd = "09:00";
        try {
            service.saveCalendar(r, "ADMIN");
            Assert.fail("上午时段倒挂应被拒绝");
        } catch (IllegalArgumentException e) {
            Assert.assertTrue(e.getMessage().contains("上午"));
        }
        BpmTimeoutModels.CalendarSaveRequest r2 = new BpmTimeoutModels.CalendarSaveRequest();
        r2.calendarCode = "BAD2";
        r2.holidays = Arrays.asList("2026/10/01");
        try {
            service.saveCalendar(r2, "ADMIN");
            Assert.fail("非法日期应被拒绝");
        } catch (IllegalArgumentException e) {
            Assert.assertTrue(e.getMessage().contains("yyyy-MM-dd"));
        }
    }

    private static BpmTimeoutModels.ScanRequest scanReq(Date now) {
        BpmTimeoutModels.ScanRequest req = new BpmTimeoutModels.ScanRequest();
        req.now = now.getTime();
        req.limit = 50;
        return req;
    }

    public static class FakeGateway implements BpmTaskActionGateway {
        boolean autoPassResult = true;
        int autoPassCalls = 0;
        List<String> escalatedTargets = new ArrayList<String>();

        @Override
        public boolean autoPass(String systemCode, BpmTaskTimeout task, String opinion) {
            autoPassCalls++;
            return autoPassResult;
        }

        @Override
        public void escalate(String systemCode, BpmTaskTimeout task, String targetUser, String message) {
            escalatedTargets.add(targetUser);
        }
    }

    public static class FakeResolver extends BpmParticipantResolver {
        List<String> leaders = new ArrayList<String>();
        String lastExpression;

        public FakeResolver() {
            super(null, null, null);
        }

        @Override
        public ParticipantResolveResult resolve(String systemCode, ParticipantResolveRequest request) {
            lastExpression = request.expression;
            ParticipantResolveResult result = new ParticipantResolveResult();
            for (String id : leaders) {
                BpmIdentityModels.User u = new BpmIdentityModels.User();
                u.setUserId(id);
                result.users.add(u);
            }
            return result;
        }
    }

    public static class RecordingNotifier implements BpmTimeoutNotifier {
        final List<BpmTimeoutModels.Notification> sent = new ArrayList<BpmTimeoutModels.Notification>();

        @Override
        public void notify(BpmTimeoutModels.Notification notification) {
            sent.add(notification);
        }
    }
}



