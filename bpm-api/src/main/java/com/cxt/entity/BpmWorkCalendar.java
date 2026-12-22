package com.cxt.entity;

import java.io.Serializable;
import java.util.Date;

/**
 * 工作日历版本（B-04）。
 */
public class BpmWorkCalendar implements Serializable {
    private static final long serialVersionUID = 1L;
    private String id;
    private String calendarCode;
    private String scope;
    private String name;
    private Integer version;
    private String workdays;
    private String morningStart;
    private String morningEnd;
    private String afternoonStart;
    private String afternoonEnd;
    private String holidaysJson;
    private String extraWorkdaysJson;
    private String status;
    private String createdBy;
    private Date createdAt;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getCalendarCode() { return calendarCode; }
    public void setCalendarCode(String calendarCode) { this.calendarCode = calendarCode; }
    public String getScope() { return scope; }
    public void setScope(String scope) { this.scope = scope; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Integer getVersion() { return version; }
    public void setVersion(Integer version) { this.version = version; }
    public String getWorkdays() { return workdays; }
    public void setWorkdays(String workdays) { this.workdays = workdays; }
    public String getMorningStart() { return morningStart; }
    public void setMorningStart(String morningStart) { this.morningStart = morningStart; }
    public String getMorningEnd() { return morningEnd; }
    public void setMorningEnd(String morningEnd) { this.morningEnd = morningEnd; }
    public String getAfternoonStart() { return afternoonStart; }
    public void setAfternoonStart(String afternoonStart) { this.afternoonStart = afternoonStart; }
    public String getAfternoonEnd() { return afternoonEnd; }
    public void setAfternoonEnd(String afternoonEnd) { this.afternoonEnd = afternoonEnd; }
    public String getHolidaysJson() { return holidaysJson; }
    public void setHolidaysJson(String holidaysJson) { this.holidaysJson = holidaysJson; }
    public String getExtraWorkdaysJson() { return extraWorkdaysJson; }
    public void setExtraWorkdaysJson(String extraWorkdaysJson) { this.extraWorkdaysJson = extraWorkdaysJson; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public Date getCreatedAt() { return createdAt; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }
}