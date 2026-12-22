package com.cxt.vo;

import java.util.Date;

/**
 * 首页 7 日趋势原始时间行（U-18），由 Java 侧按 LocalDate 分桶。
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public class HomeTrendVo {

    private Date startTime;

    private Date endTime;

    /** 分桶日期 yyyy-MM-dd（Java 侧生成） */
    private String date;

    /** 当日发起数 */
    private long started;

    /** 当日办结数 */
    private long finished;

    public Date getStartTime() {
        return startTime;
    }

    public void setStartTime(Date startTime) {
        this.startTime = startTime;
    }

    public Date getEndTime() {
        return endTime;
    }

    public void setEndTime(Date endTime) {
        this.endTime = endTime;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        this.date = date;
    }

    public long getStarted() {
        return started;
    }

    public void setStarted(long started) {
        this.started = started;
    }

    public long getFinished() {
        return finished;
    }

    public void setFinished(long finished) {
        this.finished = finished;
    }
}
