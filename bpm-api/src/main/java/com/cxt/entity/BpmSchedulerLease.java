package com.cxt.entity;

import java.io.Serializable;
import java.util.Date;

/**
 * 分布式任务租约锁（B-04）。
 */
public class BpmSchedulerLease implements Serializable {
    private static final long serialVersionUID = 1L;
    private String lockKey;
    private String ownerId;
    private Date leaseUntil;
    private Date updatedAt;

    public String getLockKey() { return lockKey; }
    public void setLockKey(String lockKey) { this.lockKey = lockKey; }
    public String getOwnerId() { return ownerId; }
    public void setOwnerId(String ownerId) { this.ownerId = ownerId; }
    public Date getLeaseUntil() { return leaseUntil; }
    public void setLeaseUntil(Date leaseUntil) { this.leaseUntil = leaseUntil; }
    public Date getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Date updatedAt) { this.updatedAt = updatedAt; }
}