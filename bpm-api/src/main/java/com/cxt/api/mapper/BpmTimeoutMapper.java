package com.cxt.api.mapper;

import com.cxt.entity.BpmSchedulerLease;
import com.cxt.entity.BpmTaskTimeout;
import com.cxt.entity.BpmTimeoutEvent;
import com.cxt.entity.BpmWorkCalendar;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

/**
 * B-04 工作日历 / 任务超时 / 超时事件 / 调度租约 Mapper。
 */
@Mapper
public interface BpmTimeoutMapper {
    BpmWorkCalendar selectActiveCalendar(@Param("calendarCode") String calendarCode, @Param("scope") String scope);

    Integer selectMaxVersion(@Param("calendarCode") String calendarCode, @Param("scope") String scope);

    int archiveCalendars(@Param("calendarCode") String calendarCode, @Param("scope") String scope);

    int insertCalendar(BpmWorkCalendar calendar);

    BpmTaskTimeout selectTimeoutByTaskId(@Param("taskId") String taskId);

    int insertTimeout(BpmTaskTimeout task);

    int updateTimeout(BpmTaskTimeout task);

    int completeTimeout(@Param("taskId") String taskId, @Param("now") Date now);

    List<BpmTaskTimeout> selectDueTimeouts(@Param("now") Date now, @Param("limit") int limit);

    int insertTimeoutEvent(BpmTimeoutEvent event);

    List<BpmTimeoutEvent> selectEventsByTask(@Param("taskId") String taskId);

    BpmSchedulerLease selectLease(@Param("lockKey") String lockKey);

    int updateLease(BpmSchedulerLease lease);

    int insertLease(BpmSchedulerLease lease);

    int releaseLease(@Param("lockKey") String lockKey, @Param("ownerId") String ownerId, @Param("now") Date now);
}