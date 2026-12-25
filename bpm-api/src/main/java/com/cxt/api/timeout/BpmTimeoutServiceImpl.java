package com.cxt.api.timeout;

import com.cxt.api.identity.BpmIdentityModels;
import com.cxt.api.identity.BpmParticipantResolver;
import com.cxt.api.identity.ParticipantResolveRequest;
import com.cxt.api.identity.ParticipantResolveResult;
import com.cxt.api.mapper.BpmTimeoutMapper;
import com.cxt.api.service.BpmAuditService;
import com.cxt.api.config.BpmConfigCenterService;
import org.flowable.engine.HistoryService;
import org.flowable.engine.history.HistoricProcessInstance;
import org.springframework.beans.factory.annotation.Autowired;
import com.cxt.entity.BpmSchedulerLease;
import com.cxt.entity.BpmTaskTimeout;
import com.cxt.entity.BpmTimeoutEvent;
import com.cxt.entity.BpmWorkCalendar;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * B-04 超时引擎：工作日历管理、任务超时注册/完成、超时扫描、提醒/升级/自动通过、租约锁与审计。
 */
@Service
public class BpmTimeoutServiceImpl {
    private static final Logger log = LoggerFactory.getLogger(BpmTimeoutServiceImpl.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");
    private static final Pattern DUE_EXPR = Pattern.compile("^\\+?(\\d+(?:\\.\\d+)?)([hd])$", Pattern.CASE_INSENSITIVE);
    private static final String LOCK_KEY = "timeout-scan";
    private static final long LEASE_MILLIS = 60000L;
    private static final long DEFAULT_RETRY_MINUTES = 5L;
    /** 全部提醒与升级动作完成后写入的哨兵时间，避免任务被扫描器反复命中。 */
    private static final Date NEVER_ACTION_AT = Date.from(
            LocalDateTime.of(9999, 12, 31, 23, 59, 59).atZone(ZoneId.systemDefault()).toInstant());

    /** 可见性放宽便于同包测试直接构造。 */
    public final BpmTimeoutMapper mapper;
    public final BpmTaskActionGateway actionGateway;
    public final BpmParticipantResolver participantResolver;
    public final BpmAuditService auditService;
    public final List<BpmTimeoutNotifier> notifiers;
    public final BpmWorkCalendarCalculator calculator = new BpmWorkCalendarCalculator();

    @Autowired(required = false)
    private BpmConfigCenterService configCenter;

    @Autowired(required = false)
    private HistoryService historyService;

    public BpmTimeoutServiceImpl(BpmTimeoutMapper mapper, BpmTaskActionGateway actionGateway,
                                 BpmParticipantResolver participantResolver, BpmAuditService auditService,
                                 List<BpmTimeoutNotifier> notifiers) {
        this.mapper = mapper;
        this.actionGateway = actionGateway;
        this.participantResolver = participantResolver;
        this.auditService = auditService;
        this.notifiers = notifiers == null ? new ArrayList<BpmTimeoutNotifier>() : notifiers;
    }

    // ---------------------------------------------------------------------
    // 工作日历
    // ---------------------------------------------------------------------

    @Transactional(rollbackFor = Exception.class)
    public BpmTimeoutModels.CalendarVo saveCalendar(BpmTimeoutModels.CalendarSaveRequest req, String operator) {
        if (req == null || blank(req.calendarCode)) {
            throw new IllegalArgumentException("calendarCode 不能为空");
        }
        String code = req.calendarCode.trim();
        String scope = blank(req.scope) ? "GLOBAL" : req.scope.trim();
        validateTimeRange(req.morningStart, req.morningEnd, "上午");
        validateTimeRange(req.afternoonStart, req.afternoonEnd, "下午");
        String workdays = blank(req.workdays) ? "1,2,3,4,5" : req.workdays.trim();
        validateWorkdays(workdays);
        validateDates(req.holidays, "holidays");
        validateDates(req.extraWorkdays, "extraWorkdays");

        Integer max = mapper.selectMaxVersion(code, scope);
        int version = (max == null ? 0 : max) + 1;
        mapper.archiveCalendars(code, scope);

        BpmWorkCalendar cal = new BpmWorkCalendar();
        cal.setId(UUID.randomUUID().toString());
        cal.setCalendarCode(code);
        cal.setScope(scope);
        cal.setName(blank(req.name) ? code : req.name.trim());
        cal.setVersion(version);
        cal.setWorkdays(workdays);
        cal.setMorningStart(blank(req.morningStart) ? "09:00" : req.morningStart.trim());
        cal.setMorningEnd(blank(req.morningEnd) ? "12:00" : req.morningEnd.trim());
        cal.setAfternoonStart(blank(req.afternoonStart) ? "13:00" : req.afternoonStart.trim());
        cal.setAfternoonEnd(blank(req.afternoonEnd) ? "18:00" : req.afternoonEnd.trim());
        cal.setHolidaysJson(toJson(req.holidays == null ? new ArrayList<String>() : req.holidays));
        cal.setExtraWorkdaysJson(toJson(req.extraWorkdays == null ? new ArrayList<String>() : req.extraWorkdays));
        cal.setStatus("ACTIVE");
        cal.setCreatedBy(operator);
        cal.setCreatedAt(new Date());
        mapper.insertCalendar(cal);
        return toCalendarVo(cal);
    }

    public BpmTimeoutModels.CalendarVo getActiveCalendar(String calendarCode, String scope) {
        if (blank(calendarCode)) {
            throw new IllegalArgumentException("calendarCode 不能为空");
        }
        String sc = blank(scope) ? "GLOBAL" : scope.trim();
        BpmWorkCalendar cal = mapper.selectActiveCalendar(calendarCode.trim(), sc);
        if (cal == null && !"GLOBAL".equals(sc)) {
            cal = mapper.selectActiveCalendar(calendarCode.trim(), "GLOBAL");
        }
        if (cal == null) {
            throw new IllegalArgumentException("工作日历不存在: " + calendarCode);
        }
        return toCalendarVo(cal);
    }

    // ---------------------------------------------------------------------
    // 任务超时注册 / 完成 / 查询
    // ---------------------------------------------------------------------

    public BpmTimeoutModels.TaskStateVo registerTask(String tenantSystemCode, BpmTimeoutModels.TaskRegisterRequest req) {
        if (req == null || blank(req.taskId)) {
            throw new IllegalArgumentException("taskId 不能为空");
        }
        String systemCode = blank(req.systemCode) ? tenantSystemCode : req.systemCode;
        if (blank(systemCode)) {
            throw new IllegalArgumentException("systemCode 不能为空");
        }
        BpmTaskTimeout existing = mapper.selectTimeoutByTaskId(req.taskId);
        if (existing != null) {
            return toTaskVo(existing);
        }
        Map<String, Object> policy = loadPolicy(systemCode, req.processKey, req.nodeId);
        double dueHours = resolveDueHours(req, systemCode, req.nodeId, policy);
        Date now = new Date();
        Date start = req.startAt != null && req.startAt > 0 ? new Date(req.startAt) : now;

        String calendarCode = blank(req.calendarCode) ? "DEFAULT" : req.calendarCode.trim();
        BpmWorkCalendar cal = mapper.selectActiveCalendar(calendarCode, systemCode);
        if (cal == null) {
            cal = mapper.selectActiveCalendar(calendarCode, "GLOBAL");
        }
        BpmWorkCalendarSnapshot snapshot = cal == null
                ? BpmWorkCalendarSnapshot.defaultSnapshot() : BpmWorkCalendarSnapshot.fromCalendar(cal);
        if (cal == null && !"DEFAULT".equals(calendarCode)) {
            snapshot.calendarCode = calendarCode;
        }
        LocalDateTime timeout = calculator.addWorkHours(toLocal(start), dueHours, snapshot);
        Date timeoutAt = toDate(timeout);

        BpmTaskTimeout task = new BpmTaskTimeout();
        task.setId(UUID.randomUUID().toString());
        task.setSystemCode(systemCode);
        task.setTaskId(req.taskId.trim());
        task.setProcInstId(req.procInstId);
        task.setNodeId(req.nodeId);
        task.setNodeName(req.nodeName);
        task.setAssignee(req.assignee);
        task.setCalendarId(cal == null ? null : cal.getId());
        task.setCalendarCode(snapshot.calendarCode);
        task.setCalendarVersion(snapshot.version);
        task.setCalendarSnapshot(snapshot.toJson());
        task.setStartAt(start);
        task.setTimeoutAt(timeoutAt);
        task.setNextActionAt(timeoutAt);
        task.setStatus("ACTIVE");
        boolean remindEnabled = req.remindEnabled != null
                ? req.remindEnabled : Boolean.parseBoolean(String.valueOf(policy.get("timeout.policy.remindEnabled")));
        int remindMax = req.remindMaxCount != null ? req.remindMaxCount
                : parseInt(policy.get("timeout.policy.remindMaxCount"), 0);
        int remindInterval = req.remindIntervalMinutes != null && req.remindIntervalMinutes > 0
                ? req.remindIntervalMinutes
                : parseInt(policy.get("timeout.policy.remindIntervalMinutes"), 60);
        boolean escalateEnabled = req.escalateEnabled != null
                ? req.escalateEnabled : Boolean.parseBoolean(String.valueOf(policy.get("timeout.policy.escalateEnabled")));
        String escalationExpression = req.escalationExpression != null && !req.escalationExpression.trim().isEmpty()
                ? req.escalationExpression.trim()
                : buildEscalationExpression(policy, req.assignee);
        boolean autoPassEnabled = req.autoPassEnabled != null
                ? req.autoPassEnabled : Boolean.parseBoolean(String.valueOf(policy.get("timeout.policy.autoPassEnabled")));
        task.setRemindEnabled(remindEnabled ? 1 : 0);
        task.setRemindMaxCount(remindMax < 0 ? 0 : remindMax);
        task.setRemindIntervalMinutes(remindInterval <= 0 ? 60 : remindInterval);
        task.setRemindCount(0);
        task.setEscalateEnabled(escalateEnabled ? 1 : 0);
        task.setEscalationDone(0);
        task.setEscalationExpression(escalationExpression);
        task.setAutoPassEnabled(autoPassEnabled ? 1 : 0);
        task.setVersion(1);
        task.setCreatedAt(now);
        task.setUpdatedAt(now);
        try {
            mapper.insertTimeout(task);
        } catch (DuplicateKeyException e) {
            // 并发注册：以已存在记录为准
            BpmTaskTimeout concurrent = mapper.selectTimeoutByTaskId(task.getTaskId());
            if (concurrent != null) {
                return toTaskVo(concurrent);
            }
            throw e;
        }
        audit(systemCode, "TASK_TIMEOUT_REGISTER", task.getTaskId(), "SUCCESS",
                "calendar=" + snapshot.calendarCode + "@v" + snapshot.version + ", timeoutAt=" + timeout);
        return toTaskVo(task);
    }

    public BpmTimeoutModels.TaskStateVo completeTask(String tenantSystemCode, String taskId) {
        if (blank(taskId)) {
            throw new IllegalArgumentException("taskId 不能为空");
        }
        BpmTaskTimeout task = mapper.selectTimeoutByTaskId(taskId);
        if (task == null) {
            throw new IllegalArgumentException("任务超时记录不存在: " + taskId);
        }
        if (!blank(tenantSystemCode) && !tenantSystemCode.equals(task.getSystemCode())) {
            throw new IllegalArgumentException("无权操作其他业务系统的任务");
        }
        if (!"ACTIVE".equals(task.getStatus())) {
            return toTaskVo(task);
        }
        mapper.completeTimeout(taskId, new Date());
        BpmTaskTimeout updated = mapper.selectTimeoutByTaskId(taskId);
        return toTaskVo(updated == null ? task : updated);
    }

    /** 流程任务完成/取消时同步关闭超时记录；不存在记录时静默跳过。 */
    public void completeTaskQuietly(String taskId) {
        if (blank(taskId)) {
            return;
        }
        try {
            BpmTaskTimeout task = mapper.selectTimeoutByTaskId(taskId.trim());
            if (task != null && "ACTIVE".equals(task.getStatus())) {
                mapper.completeTimeout(taskId.trim(), new Date());
            }
        } catch (Exception e) {
            log.debug("同步关闭超时任务记录失败 taskId={}: {}", taskId, e.getMessage());
        }
    }

    public BpmTimeoutModels.TaskStateVo getTaskState(String tenantSystemCode, String taskId) {
        if (blank(taskId)) {
            throw new IllegalArgumentException("taskId 不能为空");
        }
        BpmTaskTimeout task = mapper.selectTimeoutByTaskId(taskId);
        if (task == null) {
            throw new IllegalArgumentException("任务超时记录不存在: " + taskId);
        }
        if (!blank(tenantSystemCode) && !tenantSystemCode.equals(task.getSystemCode())) {
            throw new IllegalArgumentException("无权访问其他业务系统的任务");
        }
        return toTaskVo(task);
    }

    public List<BpmTimeoutModels.EventVo> listEvents(String taskId) {
        List<BpmTimeoutModels.EventVo> list = new ArrayList<BpmTimeoutModels.EventVo>();
        for (BpmTimeoutEvent e : mapper.selectEventsByTask(taskId)) {
            BpmTimeoutModels.EventVo vo = new BpmTimeoutModels.EventVo();
            vo.eventType = e.getEventType();
            vo.eventRound = e.getEventRound();
            vo.targetUser = e.getTargetUser();
            vo.message = e.getMessage();
            vo.createdAt = e.getCreatedAt() == null ? null : e.getCreatedAt().getTime();
            list.add(vo);
        }
        return list;
    }

    // ---------------------------------------------------------------------
    // 超时扫描
    // ---------------------------------------------------------------------

    public BpmTimeoutModels.ScanResult scan(BpmTimeoutModels.ScanRequest req) {
        int limit = req == null || req.limit == null ? 100 : Math.max(1, Math.min(500, req.limit));
        Date now = req != null && req.now != null ? new Date(req.now) : new Date();
        BpmTimeoutModels.ScanResult result = new BpmTimeoutModels.ScanResult();
        String owner = UUID.randomUUID().toString();
        if (!tryAcquireLease(LOCK_KEY, owner, now)) {
            result.skipped = true;
            result.skipReason = "timeout-scan 租约被其他节点持有";
            return result;
        }
        try {
            List<BpmTaskTimeout> due = mapper.selectDueTimeouts(now, limit);
            result.scanned = due.size();
            for (BpmTaskTimeout task : due) {
                try {
                    processTask(task.getTaskId(), now, result);
                } catch (Exception e) {
                    result.errors++;
                    result.details.add(task.getTaskId() + ": " + e.getMessage());
                    log.warn("B-04 超时任务处理失败 taskId={}", task.getTaskId(), e);
                }
            }
        } finally {
            releaseLease(LOCK_KEY, owner, now);
        }
        return result;
    }

    /**
     * 处理单个到期任务：优先自动通过；否则升级一次 + 按次数/间隔提醒。
     */
    public void processTask(String taskId, Date now, BpmTimeoutModels.ScanResult result) {
        BpmTaskTimeout task = mapper.selectTimeoutByTaskId(taskId);
        if (task == null || !"ACTIVE".equals(task.getStatus())) {
            return;
        }
        if (task.getTimeoutAt() != null && task.getTimeoutAt().after(now)) {
            return;
        }
        if (task.getNextActionAt() != null && task.getNextActionAt().after(now)) {
            return;
        }
        BpmWorkCalendarSnapshot snapshot = BpmWorkCalendarSnapshot.fromJson(task.getCalendarSnapshot());
        int interval = task.getRemindIntervalMinutes() == null || task.getRemindIntervalMinutes() <= 0
                ? 60 : task.getRemindIntervalMinutes();

        // 1. 超时自动通过
        if (task.flag(task.getAutoPassEnabled())) {
            String opinion = "超时自动通过（节点：" + (task.getNodeName() == null ? task.getNodeId() : task.getNodeName()) + "）";
            boolean ok;
            try {
                ok = actionGateway.autoPass(task.getSystemCode(), task, opinion);
            } catch (Exception e) {
                log.warn("B-04 自动通过网关异常 taskId={}", taskId, e);
                ok = false;
            }
            if (ok) {
                int oldVersion = task.getVersion();
                task.setStatus("AUTO_PASSED");
                task.setNextActionAt(null);
                task.setUpdatedAt(now);
                if (mapper.updateTimeout(task) == 0) {
                    return;
                }
                task.setVersion(oldVersion + 1);
                saveEvent(task, "AUTO_PASS", 1, task.getAssignee(), opinion, now);
                notifyAll(task, "AUTO_PASS", 1, task.getAssignee(), opinion);
                audit(task.getSystemCode(), "TASK_TIMEOUT_AUTO_PASS", taskId, "SUCCESS", opinion);
                if (result != null) {
                    result.autoPassed++;
                    result.details.add(taskId + ": AUTO_PASSED");
                }
                return;
            }
            Date retryAt = new Date(now.getTime() + Math.max(interval, DEFAULT_RETRY_MINUTES) * 60000L);
            task.setNextActionAt(retryAt);
            task.setUpdatedAt(now);
            mapper.updateTimeout(task);
            saveEvent(task, "AUTO_PASS_FAILED", 1, task.getAssignee(), opinion, now);
            audit(task.getSystemCode(), "TASK_TIMEOUT_AUTO_PASS", taskId, "ERROR", "自动通过网关返回失败，稍后重试");
            if (result != null) {
                result.autoPassFailed++;
                result.details.add(taskId + ": AUTO_PASS_FAILED");
            }
            return;
        }

        // 2. 计算本轮动作
        List<String[]> pendingEvents = new ArrayList<String[]>(); // [type, round, target, msg]
        Date nextActionAt = null;

        if (task.flag(task.getEscalateEnabled()) && !task.flag(task.getEscalationDone())) {
            String expr = blank(task.getEscalationExpression())
                    ? (blank(task.getAssignee()) ? null : "deptLeader:" + task.getAssignee())
                    : task.getEscalationExpression().trim();
            List<String> leaders = resolveEscalationTargets(task, expr);
            task.setEscalationDone(1);
            if (leaders.isEmpty()) {
                pendingEvents.add(new String[] { "ESCALATE", "1", null, "超时升级：未解析到领导（表达式 " + expr + "）" });
                if (result != null) {
                    result.details.add(taskId + ": ESCALATE_NO_TARGET");
                }
            } else {
                for (String leader : leaders) {
                    String msg = "任务【" + safeNodeName(task) + "】已超时，办理人 " + task.getAssignee() + "，请关注处理";
                    pendingEvents.add(new String[] { "ESCALATE", "1", leader, msg });
                    try {
                        actionGateway.escalate(task.getSystemCode(), task, leader, msg);
                    } catch (Exception e) {
                        log.warn("B-04 升级动作网关异常 taskId={} target={}", taskId, leader, e);
                    }
                }
                if (result != null) {
                    result.escalated++;
                }
            }
        }

        if (task.flag(task.getRemindEnabled())) {
            int count = task.getRemindCount() == null ? 0 : task.getRemindCount();
            int max = task.getRemindMaxCount() == null ? 0 : task.getRemindMaxCount();
            if (max == 0 || count < max) {
                int round = count + 1;
                String msg = "任务【" + safeNodeName(task) + "】已超时，请尽快处理（第 " + round + " 次提醒）";
                pendingEvents.add(new String[] { "REMIND", String.valueOf(round), task.getAssignee(), msg });
                task.setRemindCount(round);
                task.setLastRemindAt(now);
                if (result != null) {
                    result.reminded++;
                }
                if (max == 0 || round < max) {
                    nextActionAt = new Date(now.getTime() + interval * 60000L);
                }
            }
        }

        task.setNextActionAt(nextActionAt == null ? NEVER_ACTION_AT : nextActionAt);
        task.setUpdatedAt(now);
        if (mapper.updateTimeout(task) == 0) {
            // 乐观锁冲突：其他实例已经处理
            return;
        }
        // 状态落库成功后再写事件、通知、审计（事件唯一键保证同一轮不会被重复通知）
        for (String[] ev : pendingEvents) {
            if (!saveEvent(task, ev[0], Integer.parseInt(ev[1]), ev[2], ev[3], now)) {
                continue;
            }
            if ("REMIND".equals(ev[0])) {
                audit(task.getSystemCode(), "TASK_TIMEOUT_REMIND", taskId, "SUCCESS", "round=" + ev[1]);
            } else if ("ESCALATE".equals(ev[0])) {
                audit(task.getSystemCode(), "TASK_TIMEOUT_ESCALATE", taskId, "SUCCESS",
                        "target=" + ev[2] + (ev[2] == null ? " (未解析到领导)" : ""));
            }
            if (ev[2] != null) {
                dispatch(buildNotification(task, ev[0], Integer.parseInt(ev[1]), ev[2], ev[3]));
            }
        }
    }

    // ---------------------------------------------------------------------
    // 租约锁（DB 原子更新 + 唯一键插入，兼容 MySQL / PG）
    // ---------------------------------------------------------------------

    public boolean tryAcquireLease(String lockKey, String ownerId, Date now) {
        BpmSchedulerLease lease = new BpmSchedulerLease();
        lease.setLockKey(lockKey);
        lease.setOwnerId(ownerId);
        lease.setLeaseUntil(new Date(now.getTime() + LEASE_MILLIS));
        lease.setUpdatedAt(now);
        if (mapper.updateLease(lease) > 0) {
            return true;
        }
        try {
            return mapper.insertLease(lease) > 0;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }

    public void releaseLease(String lockKey, String ownerId, Date now) {
        try {
            mapper.releaseLease(lockKey, ownerId, now);
        } catch (Exception e) {
            log.warn("B-04 租约释放失败 lockKey={}", lockKey, e);
        }
    }

    // ---------------------------------------------------------------------
    // 内部工具
    // ---------------------------------------------------------------------

    private List<String> resolveEscalationTargets(BpmTaskTimeout task, String expression) {
        Set<String> users = new HashSet<String>();
        if (blank(expression)) {
            return new ArrayList<String>();
        }
        try {
            Map<String, Object> vars = new LinkedHashMap<String, Object>();
            vars.put("assignee", task.getAssignee());
            ParticipantResolveRequest req = new ParticipantResolveRequest(expression, task.getAssignee(), vars);
            ParticipantResolveResult res = participantResolver.resolve(task.getSystemCode(), req);
            if (res != null && res.users != null) {
                for (BpmIdentityModels.User u : res.users) {
                    if (u != null && !blank(u.getUserId())) {
                        users.add(u.getUserId());
                    }
                }
            }
        } catch (Exception e) {
            log.warn("B-04 升级对象解析失败 taskId={} expr={}: {}", task.getTaskId(), expression, e.getMessage());
        }
        return new ArrayList<String>(users);
    }

    private boolean saveEvent(BpmTaskTimeout task, String type, int round, String target, String message, Date now) {
        BpmTimeoutEvent event = new BpmTimeoutEvent();
        event.setId(UUID.randomUUID().toString());
        event.setSystemCode(task.getSystemCode());
        event.setTaskId(task.getTaskId());
        event.setEventType(type);
        event.setEventRound(round);
        event.setTargetUser(target);
        event.setMessage(message);
        event.setIdempotencyKey(task.getTaskId() + ":" + type + ":" + round + (target == null ? "" : ":" + target));
        event.setCreatedAt(now);
        try {
            return mapper.insertTimeoutEvent(event) > 0;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }

    private BpmTimeoutModels.Notification buildNotification(BpmTaskTimeout task, String type, int round,
                                                            String target, String message) {
        BpmTimeoutModels.Notification n = new BpmTimeoutModels.Notification();
        n.systemCode = task.getSystemCode();
        n.taskId = task.getTaskId();
        n.procInstId = task.getProcInstId();
        n.processKey = resolveProcessKey(task.getProcInstId());
        n.nodeId = task.getNodeId();
        n.nodeName = task.getNodeName();
        n.assignee = task.getAssignee();
        n.eventType = type;
        n.round = round;
        n.targetUser = target;
        n.message = message;
        n.timeoutAt = task.getTimeoutAt() == null ? null : task.getTimeoutAt().getTime();
        return n;
    }

    private void notifyAll(BpmTaskTimeout task, String type, int round, String target, String message) {
        dispatch(buildNotification(task, type, round, target, message));
    }

    private void dispatch(BpmTimeoutModels.Notification n) {
        for (BpmTimeoutNotifier notifier : notifiers) {
            try {
                notifier.notify(n);
            } catch (Exception e) {
                log.warn("B-04 通知投递失败 notifier={} taskId={}: {}", notifier.getClass().getSimpleName(),
                        n.taskId, e.getMessage());
            }
        }
    }

    private void audit(String systemCode, String action, String target, String result, String detail) {
        try {
            auditService.record(systemCode, null, action, target, result, null, null, null, detail);
        } catch (Exception e) {
            log.warn("B-04 审计写入失败 action={} target={}: {}", action, target, e.getMessage());
        }
    }

    private Map<String, Object> loadPolicy(String systemCode, String processKey, String nodeId) {
        Map<String, Object> policy = new LinkedHashMap<String, Object>();
        policy.put("timeout.policy.remindEnabled", "false");
        policy.put("timeout.policy.remindMaxCount", "0");
        policy.put("timeout.policy.remindIntervalMinutes", "60");
        policy.put("timeout.policy.escalateEnabled", "false");
        policy.put("timeout.policy.escalateType", "leader");
        policy.put("timeout.policy.escalateTarget", "");
        policy.put("timeout.policy.escalateLevel", "1");
        policy.put("timeout.policy.escalationExpression", null);
        policy.put("timeout.policy.autoPassEnabled", "false");
        policy.put("timeout.policy.dueHours", null);
        if (configCenter == null) {
            return policy;
        }
        String nodeScopeKey = blank(processKey) || blank(nodeId) ? null : processKey.trim() + ":" + nodeId.trim();
        try {
            for (String key : new ArrayList<String>(policy.keySet())) {
                if ("timeout.policy.autoPassEnabled".equals(key) && nodeScopeKey == null) {
                    continue;
                }
                String value = configCenter.getValue(key, systemCode, processKey, nodeScopeKey, null);
                if (value != null && !value.trim().isEmpty()) {
                    policy.put(key, value);
                }
            }
        } catch (Exception e) {
            log.warn("读取超时策略失败 systemCode={} processKey={} nodeId={}: {}",
                    systemCode, processKey, nodeId, e.getMessage());
        }
        return policy;
    }

    private String buildEscalationExpression(Map<String, Object> policy, String assignee) {
        if (policy == null) {
            return null;
        }
        String type = text(policy.get("timeout.policy.escalateType"));
        if (blank(type)) {
            String legacy = text(policy.get("timeout.policy.escalationExpression"));
            if (!blank(legacy)) {
                return legacy;
            }
            type = "leader";
        }
        if ("user".equalsIgnoreCase(type) || "role".equalsIgnoreCase(type)) {
            String target = text(policy.get("timeout.policy.escalateTarget"));
            return blank(target) ? null : type.toLowerCase() + ":" + target.trim();
        }
        if (blank(assignee)) {
            return null;
        }
        int level = parseInt(policy.get("timeout.policy.escalateLevel"), 1);
        return "deptLeader:" + assignee.trim() + (level > 1 ? ":" + level : "");
    }

    private String resolveProcessKey(String procInstId) {
        if (historyService == null || blank(procInstId)) {
            return null;
        }
        try {
            HistoricProcessInstance instance = historyService.createHistoricProcessInstanceQuery()
                    .processInstanceId(procInstId).singleResult();
            return instance == null ? null : instance.getProcessDefinitionKey();
        } catch (Exception e) {
            log.debug("读取流程定义 Key 失败 procInstId={}: {}", procInstId, e.getMessage());
            return null;
        }
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static int parseInt(Object value, int defaultValue) {
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (Exception e) {
            return defaultValue;
        }
    }

    private double resolveDueHours(BpmTimeoutModels.TaskRegisterRequest req, String systemCode, String nodeId,
                                   Map<String, Object> policy) {
        if (req.dueHours != null && req.dueHours > 0) {
            return req.dueHours;
        }
        Object policyDue = policy == null ? null : policy.get("timeout.policy.dueHours");
        if (req.dueHours == null && (req.dueExpression == null || req.dueExpression.trim().isEmpty())
                && policyDue != null && !String.valueOf(policyDue).trim().isEmpty()) {
            try {
                double v = Double.parseDouble(String.valueOf(policyDue).trim());
                if (v > 0) {
                    return v;
                }
            } catch (NumberFormatException ignore) {
                // fall through
            }
        }
        if (!blank(req.dueExpression)) {
            Matcher m = DUE_EXPR.matcher(req.dueExpression.trim());
            if (m.matches()) {
                double value = Double.parseDouble(m.group(1));
                if (value <= 0) {
                    throw new IllegalArgumentException("dueExpression 必须大于 0");
                }
                // +3d 按每日 8 工作小时折算为 24 工作小时
                return "d".equalsIgnoreCase(m.group(2)) ? value * 8D : value;
            }
        }
        throw new IllegalArgumentException("必须提供大于 0 的 dueHours 或形如 +24h / +3d 的 dueExpression");
    }

    private void validateTimeRange(String start, String end, String label) {
        try {
            LocalTime s = LocalTime.parse(blank(start) ? ("上午".equals(label) ? "09:00" : "13:00") : start.trim(), HHMM);
            LocalTime e = LocalTime.parse(blank(end) ? ("上午".equals(label) ? "12:00" : "18:00") : end.trim(), HHMM);
            if (!s.isBefore(e)) {
                throw new IllegalArgumentException(label + "工作时段开始必须早于结束");
            }
        } catch (IllegalArgumentException e) {
            if (e.getMessage() != null && e.getMessage().contains("开始必须早于结束")) {
                throw e;
            }
            throw new IllegalArgumentException(label + "工作时段格式必须为 HH:mm");
        }
    }

    private void validateWorkdays(String workdays) {
        for (String part : workdays.split(",")) {
            String p = part.trim();
            if (p.isEmpty()) {
                continue;
            }
            try {
                int d = Integer.parseInt(p);
                if (d < 1 || d > 7) {
                    throw new IllegalArgumentException("workdays 仅允许 1-7（周一至周日）");
                }
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("workdays 仅允许数字 1-7，以逗号分隔");
            }
        }
    }

    private void validateDates(List<String> dates, String field) {
        if (dates == null) {
            return;
        }
        for (String d : dates) {
            try {
                LocalDate.parse(d);
            } catch (Exception e) {
                throw new IllegalArgumentException(field + " 日期格式必须为 yyyy-MM-dd: " + d);
            }
        }
    }

    private String toJson(Object obj) {
        try {
            return JSON.writeValueAsString(obj);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private BpmTimeoutModels.CalendarVo toCalendarVo(BpmWorkCalendar c) {
        BpmTimeoutModels.CalendarVo vo = new BpmTimeoutModels.CalendarVo();
        vo.id = c.getId();
        vo.calendarCode = c.getCalendarCode();
        vo.scope = c.getScope();
        vo.name = c.getName();
        vo.version = c.getVersion();
        vo.workdays = c.getWorkdays();
        vo.morningStart = c.getMorningStart();
        vo.morningEnd = c.getMorningEnd();
        vo.afternoonStart = c.getAfternoonStart();
        vo.afternoonEnd = c.getAfternoonEnd();
        vo.holidays = BpmWorkCalendarSnapshot.parseList(c.getHolidaysJson());
        vo.extraWorkdays = BpmWorkCalendarSnapshot.parseList(c.getExtraWorkdaysJson());
        vo.status = c.getStatus();
        vo.createdAt = c.getCreatedAt() == null ? null : c.getCreatedAt().getTime();
        return vo;
    }

    public BpmTimeoutModels.TaskStateVo toTaskVo(BpmTaskTimeout t) {
        BpmTimeoutModels.TaskStateVo vo = new BpmTimeoutModels.TaskStateVo();
        vo.taskId = t.getTaskId();
        vo.systemCode = t.getSystemCode();
        vo.status = t.getStatus();
        vo.calendarCode = t.getCalendarCode();
        vo.calendarVersion = t.getCalendarVersion();
        vo.startAt = t.getStartAt() == null ? null : t.getStartAt().getTime();
        vo.timeoutAt = t.getTimeoutAt() == null ? null : t.getTimeoutAt().getTime();
        vo.nextActionAt = t.getNextActionAt() == null ? null : t.getNextActionAt().getTime();
        vo.remindCount = t.getRemindCount();
        vo.escalateEnabled = t.flag(t.getEscalateEnabled());
        vo.escalationDone = t.flag(t.getEscalationDone());
        vo.autoPassEnabled = t.flag(t.getAutoPassEnabled());
        vo.version = t.getVersion();
        return vo;
    }

    private LocalDateTime toLocal(Date d) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(d.getTime()), ZoneId.systemDefault());
    }

    private Date toDate(LocalDateTime dt) {
        return Date.from(dt.atZone(ZoneId.systemDefault()).toInstant());
    }

    private String safeNodeName(BpmTaskTimeout task) {
        if (!blank(task.getNodeName())) {
            return task.getNodeName();
        }
        return blank(task.getNodeId()) ? task.getTaskId() : task.getNodeId();
    }

    private static boolean blank(String s) {
        return s == null || s.trim().isEmpty();
    }
}

