package com.cxt.api.timeout;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Set;

/**
 * 工作日历计算内核（B-04）：只在工作日的工作时段内消耗工时。
 * 默认工作日 1-5（周一至周五），上午 09:00-12:00、下午 13:00-18:00，每日 8 工作小时；
 * 法定节假日跳过，调休补班日按工作日处理；节点配置 24（工作小时）从周五 09:00 开始，顺延到第三个工作日 18:00。
 */
public class BpmWorkCalendarCalculator {
    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    public boolean isWorkingDay(LocalDate date, BpmWorkCalendarSnapshot snapshot) {
        String key = date.toString();
        if (snapshot.extraWorkdaySet().contains(key)) {
            return true;
        }
        if (snapshot.holidaySet().contains(key)) {
            return false;
        }
        Set<Integer> workdays = snapshot.workdaySet();
        DayOfWeek dow = date.getDayOfWeek();
        int iso = dow.getValue();
        return workdays.contains(iso);
    }

    /**
     * 从 start 起推进 workHours 个工作小时。
     */
    public LocalDateTime addWorkHours(LocalDateTime start, double workHours, BpmWorkCalendarSnapshot snapshot) {
        if (start == null) {
            throw new IllegalArgumentException("start 不能为空");
        }
        if (workHours < 0) {
            throw new IllegalArgumentException("workHours 不能为负数");
        }
        if (snapshot == null) {
            snapshot = BpmWorkCalendarSnapshot.defaultSnapshot();
        }
        double remaining = workHours;
        if (remaining <= 1e-9) {
            return start;
        }
        LocalDateTime cursor = start;
        LocalDate date = start.toLocalDate();
        LocalTime[] morning = interval(snapshot.morningStart, snapshot.morningEnd);
        LocalTime[] afternoon = interval(snapshot.afternoonStart, snapshot.afternoonEnd);
        for (int guard = 0; guard < 3660; guard++) {
            if (isWorkingDay(date, snapshot)) {
                LocalTime[][] intervals = new LocalTime[][] { morning, afternoon };
                for (LocalTime[] interval : intervals) {
                    if (interval == null) {
                        continue;
                    }
                    LocalDateTime s = date.atTime(interval[0]);
                    LocalDateTime e = date.atTime(interval[1]);
                    if (!cursor.isBefore(e)) {
                        continue;
                    }
                    if (cursor.isBefore(s)) {
                        cursor = s;
                    }
                    double avail = Duration.between(cursor, e).getSeconds() / 3600.0;
                    if (remaining <= avail + 1e-9) {
                        return cursor.plusSeconds(Math.round(remaining * 3600.0));
                    }
                    remaining -= avail;
                    cursor = e;
                }
            }
            date = date.plusDays(1);
            cursor = date.atStartOfDay();
        }
        throw new IllegalStateException("工作日历计算超过最大顺延天数，请检查日历配置");
    }

    /**
     * 计算 end 之前（不含 end）已经过的工作小时，用于超时工时统计与校验。
     */
    public double workHoursBetween(LocalDateTime start, LocalDateTime end, BpmWorkCalendarSnapshot snapshot) {
        if (start == null || end == null || !end.isAfter(start)) {
            return 0D;
        }
        if (snapshot == null) {
            snapshot = BpmWorkCalendarSnapshot.defaultSnapshot();
        }
        LocalTime[] morning = interval(snapshot.morningStart, snapshot.morningEnd);
        LocalTime[] afternoon = interval(snapshot.afternoonStart, snapshot.afternoonEnd);
        double total = 0D;
        LocalDate date = start.toLocalDate();
        LocalDate lastDate = end.toLocalDate();
        LocalDateTime cursor = start;
        while (!date.isAfter(lastDate)) {
            if (isWorkingDay(date, snapshot)) {
                LocalTime[][] intervals = new LocalTime[][] { morning, afternoon };
                for (LocalTime[] interval : intervals) {
                    if (interval == null) {
                        continue;
                    }
                    LocalDateTime s = date.atTime(interval[0]);
                    LocalDateTime e = date.atTime(interval[1]);
                    LocalDateTime from = cursor.isAfter(s) ? cursor : s;
                    LocalDateTime to = end.isBefore(e) ? end : e;
                    if (from.isBefore(to)) {
                        total += Duration.between(from, to).getSeconds() / 3600.0;
                    }
                }
            }
            date = date.plusDays(1);
        }
        return total;
    }

    private LocalTime[] interval(String start, String end) {
        try {
            LocalTime s = LocalTime.parse(start, HHMM);
            LocalTime e = LocalTime.parse(end, HHMM);
            if (!s.isBefore(e)) {
                return null;
            }
            return new LocalTime[] { s, e };
        } catch (Exception e) {
            return null;
        }
    }
}