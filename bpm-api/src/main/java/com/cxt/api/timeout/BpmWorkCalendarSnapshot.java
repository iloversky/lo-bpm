package com.cxt.api.timeout;

import com.cxt.entity.BpmWorkCalendar;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 工作日历快照：任务创建时固化，后续超时计算只认快照，不受日历新版本影响。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class BpmWorkCalendarSnapshot {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    public String calendarCode = "DEFAULT";
    public int version = 1;
    public String workdays = "1,2,3,4,5";
    public String morningStart = "09:00";
    public String morningEnd = "12:00";
    public String afternoonStart = "13:00";
    public String afternoonEnd = "18:00";
    public List<String> holidays = new ArrayList<String>();
    public List<String> extraWorkdays = new ArrayList<String>();

    public static BpmWorkCalendarSnapshot defaultSnapshot() {
        return new BpmWorkCalendarSnapshot();
    }

    public static BpmWorkCalendarSnapshot fromCalendar(BpmWorkCalendar calendar) {
        BpmWorkCalendarSnapshot s = new BpmWorkCalendarSnapshot();
        if (calendar == null) {
            return s;
        }
        s.calendarCode = calendar.getCalendarCode() == null ? "DEFAULT" : calendar.getCalendarCode();
        s.version = calendar.getVersion() == null ? 1 : calendar.getVersion();
        s.workdays = calendar.getWorkdays() == null ? "1,2,3,4,5" : calendar.getWorkdays();
        s.morningStart = calendar.getMorningStart() == null ? "09:00" : calendar.getMorningStart();
        s.morningEnd = calendar.getMorningEnd() == null ? "12:00" : calendar.getMorningEnd();
        s.afternoonStart = calendar.getAfternoonStart() == null ? "13:00" : calendar.getAfternoonStart();
        s.afternoonEnd = calendar.getAfternoonEnd() == null ? "18:00" : calendar.getAfternoonEnd();
        s.holidays = parseList(calendar.getHolidaysJson());
        s.extraWorkdays = parseList(calendar.getExtraWorkdaysJson());
        return s;
    }

    public String toJson() {
        try {
            return MAPPER.writeValueAsString(this);
        } catch (Exception e) {
            throw new IllegalStateException("工作日历快照序列化失败: " + e.getMessage(), e);
        }
    }

    public static BpmWorkCalendarSnapshot fromJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            return defaultSnapshot();
        }
        try {
            return MAPPER.readValue(json, BpmWorkCalendarSnapshot.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("工作日历快照解析失败: " + e.getMessage(), e);
        }
    }

    public Set<Integer> workdaySet() {
        Set<Integer> set = new HashSet<Integer>();
        if (workdays == null) {
            return set;
        }
        for (String part : workdays.split(",")) {
            String p = part.trim();
            if (!p.isEmpty()) {
                try {
                    set.add(Integer.valueOf(p));
                } catch (NumberFormatException ignore) {
                    // 非法项忽略
                }
            }
        }
        return set;
    }

    public Set<String> holidaySet() {
        return new HashSet<String>(holidays == null ? new ArrayList<String>() : holidays);
    }

    public Set<String> extraWorkdaySet() {
        return new HashSet<String>(extraWorkdays == null ? new ArrayList<String>() : extraWorkdays);
    }

    public static List<String> parseList(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new ArrayList<String>();
        }
        try {
            String[] arr = MAPPER.readValue(json, String[].class);
            return new ArrayList<String>(Arrays.asList(arr));
        } catch (Exception e) {
            return new ArrayList<String>();
        }
    }
}