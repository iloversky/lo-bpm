package com.cxt.api.concurrency;

import com.cxt.api.mapper.BpmConcurrencyMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.UUID;

/**
 * B-07 集群互斥锁：DB 条件更新 + 唯一键插入，支持租约过期接管与阻塞获取；替代 JVM synchronized 跨节点失效问题。
 */
@Service
public class BpmClusterLockService {
    public final BpmConcurrencyMapper mapper;
    private long defaultLeaseMillis = 30000L;

    public BpmClusterLockService(BpmConcurrencyMapper mapper) {
        this.mapper = mapper;
    }

    public void setDefaultLeaseMillis(long defaultLeaseMillis) {
        this.defaultLeaseMillis = defaultLeaseMillis;
    }

    /**
     * 阻塞获取锁，返回持有者令牌；超时返回 null。
     */
    public String lockBlocking(String lockKey, long waitMillis) {
        String owner = UUID.randomUUID().toString();
        long deadline = System.currentTimeMillis() + Math.max(0L, waitMillis);
        while (true) {
            long now = System.currentTimeMillis();
            if (tryAcquireWithOwner(lockKey, owner, now)) {
                return owner;
            }
            if (now >= deadline) {
                return null;
            }
            try {
                Thread.sleep(Math.min(25L, Math.max(1L, deadline - now)));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
    }

    public boolean tryAcquireWithOwner(String lockKey, String ownerId, long nowMillis) {
        Date now = new Date(nowMillis);
        Date leaseUntil = new Date(nowMillis + defaultLeaseMillis);
        try {
            if (mapper.updateClusterLock(lockKey, ownerId, leaseUntil, now) > 0) {
                return true;
            }
            return mapper.insertClusterLock(lockKey, ownerId, leaseUntil, now) > 0;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }

    public void unlock(String lockKey, String ownerId) {
        if (lockKey != null && ownerId != null) {
            mapper.deleteClusterLock(lockKey, ownerId);
        }
    }
}