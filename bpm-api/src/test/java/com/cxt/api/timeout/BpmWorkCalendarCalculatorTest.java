package com.cxt.api.timeout;

import org.junit.Assert;
import org.junit.Test;

import java.time.LocalDateTime;
import java.util.Arrays;

/**
 * B-04 工作日历计算内核测试。
 */
public class BpmWorkCalendarCalculatorTest {
    private final BpmWorkCalendarCalculator calc = new BpmWorkCalendarCalculator();

    @Test
    public void default24HoursFromMondayIsWednesday1800() {
        BpmWorkCalendarSnapshot s = BpmWorkCalendarSnapshot.defaultSnapshot();
        LocalDateTime start = LocalDateTime.of(2026, 10, 5, 9, 0); // 周一
        Assert.assertEquals(LocalDateTime.of(2026, 10, 7, 18, 0), calc.addWorkHours(start, 24, s));
    }

    @Test
    public void holidayIsSkipped() {
        BpmWorkCalendarSnapshot s = BpmWorkCalendarSnapshot.defaultSnapshot();
        s.holidays = Arrays.asList("2026-10-06");
        LocalDateTime start = LocalDateTime.of(2026, 10, 5, 9, 0);
        Assert.assertEquals(LocalDateTime.of(2026, 10, 8, 18, 0), calc.addWorkHours(start, 24, s));
    }

    @Test
    public void weekendAndLunchBreakAreSkipped() {
        BpmWorkCalendarSnapshot s = BpmWorkCalendarSnapshot.defaultSnapshot();
        // 周五 09:00 + 24 工作小时 = 下周二 18:00
        Assert.assertEquals(LocalDateTime.of(2026, 10, 13, 18, 0),
                calc.addWorkHours(LocalDateTime.of(2026, 10, 9, 9, 0), 24, s));
        // 上午 10:00 + 4 工作小时：10-12 用 2h，午休 12-13，13-15 再用 2h
        Assert.assertEquals(LocalDateTime.of(2026, 10, 5, 15, 0),
                calc.addWorkHours(LocalDateTime.of(2026, 10, 5, 10, 0), 4, s));
        // 周五 18:00 之后开始，直接顺延到周一 09:00 起算
        Assert.assertEquals(LocalDateTime.of(2026, 10, 12, 10, 0),
                calc.addWorkHours(LocalDateTime.of(2026, 10, 9, 18, 30), 1, s));
    }

    @Test
    public void extraWorkdayOverridesWeekend() {
        BpmWorkCalendarSnapshot s = BpmWorkCalendarSnapshot.defaultSnapshot();
        s.extraWorkdays = Arrays.asList("2026-10-10"); // 周六补班
        // 周五 09:00 + 16h：周五 8h，周六补班 8h -> 周六 18:00
        Assert.assertEquals(LocalDateTime.of(2026, 10, 10, 18, 0),
                calc.addWorkHours(LocalDateTime.of(2026, 10, 9, 9, 0), 16, s));
        Assert.assertTrue(calc.isWorkingDay(java.time.LocalDate.of(2026, 10, 10), s));
    }

    @Test
    public void workHoursBetweenCountsOnlyWorkIntervals() {
        BpmWorkCalendarSnapshot s = BpmWorkCalendarSnapshot.defaultSnapshot();
        double h = calc.workHoursBetween(LocalDateTime.of(2026, 10, 5, 10, 0),
                LocalDateTime.of(2026, 10, 5, 15, 0), s);
        Assert.assertEquals(4.0, h, 0.0001);
        double zero = calc.workHoursBetween(LocalDateTime.of(2026, 10, 5, 12, 0),
                LocalDateTime.of(2026, 10, 5, 13, 0), s);
        Assert.assertEquals(0.0, zero, 0.0001);
    }
}