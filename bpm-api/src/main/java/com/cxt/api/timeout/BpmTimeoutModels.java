package com.cxt.api.timeout;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * B-04 超时引擎请求 / 响应模型。
 */
public final class BpmTimeoutModels {
    private BpmTimeoutModels() {
    }

    public static class TaskRegisterRequest implements Serializable {
        private static final long serialVersionUID = 1L;
        public String systemCode;
        public String taskId;
        public String procInstId;
        /** 流程模板 Key，用于按“节点 > 流程 > 业务系统 > 全局”解析超时策略。 */
        public String processKey;
        public String nodeId;
        public String nodeName;
        public String assignee;
        /** 超时工时（工作小时），例如 24 表示 3 个默认工作日。 */
        public Double dueHours;
        /** 或使用到期表达式：+24h / +3d（1d 按 8 工作小时折算）。 */
        public String dueExpression;
        /** 可选：指定业务系统作用域下的日历编码，缺省用默认日历。 */
        public String calendarCode;
        public Boolean remindEnabled;
        public Integer remindMaxCount;
        public Integer remindIntervalMinutes;
        public Boolean escalateEnabled;
        public String escalationExpression;
        public Boolean autoPassEnabled;
        /** 指定任务创建时间（毫秒），缺省当前时间，便于回放与测试。 */
        public Long startAt;
    }

    public static class TaskStateVo implements Serializable {
        private static final long serialVersionUID = 1L;
        public String taskId;
        public String systemCode;
        public String status;
        public String calendarCode;
        public Integer calendarVersion;
        public Long startAt;
        public Long timeoutAt;
        public Long nextActionAt;
        public Integer remindCount;
        public Boolean escalateEnabled;
        public Boolean escalationDone;
        public Boolean autoPassEnabled;
        public Integer version;
    }

    public static class ScanRequest implements Serializable {
        private static final long serialVersionUID = 1L;
        public Integer limit;
        /** 指定扫描时间（毫秒），缺省当前时间。 */
        public Long now;
    }

    public static class ScanResult implements Serializable {
        private static final long serialVersionUID = 1L;
        public boolean skipped;
        public String skipReason;
        public int scanned;
        public int reminded;
        public int escalated;
        public int autoPassed;
        public int autoPassFailed;
        public int errors;
        public List<String> details = new ArrayList<String>();
    }

    public static class CalendarSaveRequest implements Serializable {
        private static final long serialVersionUID = 1L;
        public String calendarCode;
        public String scope;
        public String name;
        public String workdays;
        public String morningStart;
        public String morningEnd;
        public String afternoonStart;
        public String afternoonEnd;
        public List<String> holidays;
        public List<String> extraWorkdays;
    }

    public static class CalendarVo implements Serializable {
        private static final long serialVersionUID = 1L;
        public String id;
        public String calendarCode;
        public String scope;
        public String name;
        public Integer version;
        public String workdays;
        public String morningStart;
        public String morningEnd;
        public String afternoonStart;
        public String afternoonEnd;
        public List<String> holidays;
        public List<String> extraWorkdays;
        public String status;
        public Long createdAt;
    }

    public static class Notification implements Serializable {
        private static final long serialVersionUID = 1L;
        public String systemCode;
        public String taskId;
        public String procInstId;
        public String processKey;
        public String nodeId;
        public String nodeName;
        public String assignee;
        public String eventType;
        public int round;
        public String targetUser;
        public String message;
        public Long timeoutAt;
    }

    public static class EventVo implements Serializable {
        private static final long serialVersionUID = 1L;
        public String eventType;
        public Integer eventRound;
        public String targetUser;
        public String message;
        public Long createdAt;
    }
}