package com.cxt.api.support;

import com.cxt.api.mapper.BpmTimeoutMapper;
import com.cxt.entity.BpmSchedulerLease;
import com.cxt.entity.BpmTaskTimeout;
import com.cxt.entity.BpmTimeoutEvent;
import com.cxt.entity.BpmWorkCalendar;
import org.springframework.dao.DuplicateKeyException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * B-04 内存 Mapper：模拟唯一键、乐观锁、租约条件更新。
 */
public class InMemoryBpmTimeoutMapper implements BpmTimeoutMapper {
    public final List<BpmWorkCalendar> calendars = new ArrayList<BpmWorkCalendar>();
    public final Map<String, BpmTaskTimeout> tasks = new HashMap<String, BpmTaskTimeout>();
    public final List<BpmTimeoutEvent> events = new ArrayList<BpmTimeoutEvent>();
    public final Set<String> eventKeys = new HashSet<String>();
    public final Map<String, BpmSchedulerLease> leases = new HashMap<String, BpmSchedulerLease>();

    @Override
    public synchronized BpmWorkCalendar selectActiveCalendar(String calendarCode, String scope) {
        BpmWorkCalendar best = null;
        for (BpmWorkCalendar c : calendars) {
            if (c.getCalendarCode().equals(calendarCode) && c.getScope().equals(scope)
                    && "ACTIVE".equals(c.getStatus())) {
                if (best == null || c.getVersion() > best.getVersion()) {
                    best = c;
                }
            }
        }
        return best;
    }

    @Override
    public synchronized Integer selectMaxVersion(String calendarCode, String scope) {
        Integer max = null;
        for (BpmWorkCalendar c : calendars) {
            if (c.getCalendarCode().equals(calendarCode) && c.getScope().equals(scope)) {
                if (max == null || c.getVersion() > max) {
                    max = c.getVersion();
                }
            }
        }
        return max;
    }

    @Override
    public synchronized int archiveCalendars(String calendarCode, String scope) {
        int n = 0;
        for (BpmWorkCalendar c : calendars) {
            if (c.getCalendarCode().equals(calendarCode) && c.getScope().equals(scope)
                    && "ACTIVE".equals(c.getStatus())) {
                c.setStatus("ARCHIVED");
                n++;
            }
        }
        return n;
    }

    @Override
    public synchronized int insertCalendar(BpmWorkCalendar calendar) {
        calendars.add(calendar);
        return 1;
    }

    @Override
    public synchronized BpmTaskTimeout selectTimeoutByTaskId(String taskId) {
        return tasks.get(taskId);
    }

    @Override
    public synchronized int insertTimeout(BpmTaskTimeout task) {
        if (tasks.containsKey(task.getTaskId())) {
            throw new DuplicateKeyException("uk_bpm_task_timeout_task");
        }
        tasks.put(task.getTaskId(), task);
        return 1;
    }

    @Override
    public synchronized int updateTimeout(BpmTaskTimeout task) {
        BpmTaskTimeout stored = tasks.get(task.getTaskId());
        if (stored == null || !stored.getVersion().equals(task.getVersion())) {
            return 0;
        }
        task.setVersion(task.getVersion() + 1);
        tasks.put(task.getTaskId(), task);
        return 1;
    }

    @Override
    public synchronized int completeTimeout(String taskId, Date now) {
        BpmTaskTimeout stored = tasks.get(taskId);
        if (stored == null || !"ACTIVE".equals(stored.getStatus())) {
            return 0;
        }
        stored.setStatus("COMPLETED");
        stored.setVersion(stored.getVersion() + 1);
        stored.setUpdatedAt(now);
        return 1;
    }

    @Override
    public synchronized List<BpmTaskTimeout> selectDueTimeouts(Date now, int limit) {
        List<BpmTaskTimeout> list = new ArrayList<BpmTaskTimeout>();
        for (BpmTaskTimeout t : tasks.values()) {
            if (!"ACTIVE".equals(t.getStatus())) {
                continue;
            }
            if (t.getTimeoutAt() == null || t.getTimeoutAt().after(now)) {
                continue;
            }
            if (t.getNextActionAt() != null && t.getNextActionAt().after(now)) {
                continue;
            }
            list.add(t);
        }
        Collections.sort(list, new Comparator<BpmTaskTimeout>() {
            @Override
            public int compare(BpmTaskTimeout a, BpmTaskTimeout b) {
                return a.getTimeoutAt().compareTo(b.getTimeoutAt());
            }
        });
        if (list.size() > limit) {
            return new ArrayList<BpmTaskTimeout>(list.subList(0, limit));
        }
        return list;
    }

    @Override
    public synchronized int insertTimeoutEvent(BpmTimeoutEvent event) {
        if (!eventKeys.add(event.getIdempotencyKey())) {
            throw new DuplicateKeyException("uk_bpm_timeout_event_idem");
        }
        events.add(event);
        return 1;
    }

    @Override
    public synchronized List<BpmTimeoutEvent> selectEventsByTask(String taskId) {
        List<BpmTimeoutEvent> list = new ArrayList<BpmTimeoutEvent>();
        for (BpmTimeoutEvent e : events) {
            if (e.getTaskId().equals(taskId)) {
                list.add(e);
            }
        }
        return list;
    }

    @Override
    public synchronized BpmSchedulerLease selectLease(String lockKey) {
        return leases.get(lockKey);
    }

    @Override
    public synchronized int updateLease(BpmSchedulerLease lease) {
        BpmSchedulerLease stored = leases.get(lease.getLockKey());
        if (stored == null) {
            return 0;
        }
        boolean free = stored.getOwnerId() == null || stored.getLeaseUntil() == null
                || stored.getLeaseUntil().before(lease.getUpdatedAt());
        if (!free) {
            return 0;
        }
        stored.setOwnerId(lease.getOwnerId());
        stored.setLeaseUntil(lease.getLeaseUntil());
        stored.setUpdatedAt(lease.getUpdatedAt());
        return 1;
    }

    @Override
    public synchronized int insertLease(BpmSchedulerLease lease) {
        if (leases.containsKey(lease.getLockKey())) {
            throw new DuplicateKeyException("bpm_scheduler_lease PK");
        }
        leases.put(lease.getLockKey(), lease);
        return 1;
    }

    @Override
    public synchronized int releaseLease(String lockKey, String ownerId, Date now) {
        BpmSchedulerLease stored = leases.get(lockKey);
        if (stored == null || !ownerId.equals(stored.getOwnerId())) {
            return 0;
        }
        stored.setOwnerId(null);
        stored.setLeaseUntil(null);
        stored.setUpdatedAt(now);
        return 1;
    }
}
