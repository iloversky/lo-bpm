package com.cxt.api.concurrency;

import com.cxt.api.mapper.BpmConcurrencyMapper;
import com.cxt.api.support.InMemoryBpmTimeoutMapper;
import com.cxt.api.support.RecordingBpmAuditService;
import com.cxt.api.timeout.BpmTimeoutModels;
import com.cxt.api.timeout.BpmTimeoutServiceImpl;
import com.cxt.api.timeout.BpmTimeoutServiceImplTest;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.springframework.dao.DuplicateKeyException;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * B-07 并发安全测试矩阵：集群锁、幂等执行器并发/重放/冲突/过期、集群调度去重、锁替换检查。
 */
public class BpmConcurrencyTest {
    private InMemoryConcurrencyMapper mapper;
    private BpmClusterLockService lockService;
    private BpmIdempotencyService idemService;

    @Before
    public void setUp() {
        mapper = new InMemoryConcurrencyMapper();
        lockService = new BpmClusterLockService(mapper);
        idemService = new BpmIdempotencyService(mapper);
        idemService.setWaitMillis(3000L);
    }

    @Test
    public void clusterLockMutualExclusionAndLeaseTakeover() throws Exception {
        String owner1 = lockService.lockBlocking("process-definition:D1", 200L);
        Assert.assertNotNull(owner1);
        // 其他节点在租约期内无法获取
        Assert.assertNull(lockService.lockBlocking("process-definition:D1", 100L));

        // 另一个线程等待释放后成功
        final String[] holder = new String[1];
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                holder[0] = lockService.lockBlocking("process-definition:D1", 1000L);
            }
        });
        t.start();
        Thread.sleep(120L);
        Assert.assertTrue(t.isAlive());
        lockService.unlock("process-definition:D1", owner1);
        t.join(1500L);
        Assert.assertNotNull(holder[0]);

        // 租约过期可接管；旧持有者晚到 unlock 不会删掉新持有者的锁
        lockService.setDefaultLeaseMillis(40L);
        String oldOwner = lockService.lockBlocking("k2", 100L);
        Assert.assertNotNull(oldOwner);
        Thread.sleep(80L);
        String newOwner = lockService.lockBlocking("k2", 100L);
        Assert.assertNotNull(newOwner);
        lockService.unlock("k2", oldOwner);
        Assert.assertEquals(newOwner, mapper.locks.get("k2").get("owner_id"));
        lockService.unlock("k2", newOwner);
        String after = lockService.lockBlocking("k2", 50L);
        Assert.assertNotNull(after);
        lockService.unlock("k2", after);
    }

    @Test
    public void idempotencyReplayConflictFailureAndBypass() {
        final AtomicInteger calls = new AtomicInteger(0);
        BpmIdempotencyService.IdempotencyResult r1 = idemService.execute("S1", "K1", "{\"id\":1}",
                new java.util.function.Supplier<String>() {
                    public String get() {
                        calls.incrementAndGet();
                        return "RESP-" + calls.get();
                    }
                });
        Assert.assertFalse(r1.replayed);
        Assert.assertEquals("RESP-1", r1.responseJson);
        BpmIdempotencyService.IdempotencyResult r2 = idemService.execute("S1", "K1", "{\"id\":1}",
                new java.util.function.Supplier<String>() {
                    public String get() {
                        calls.incrementAndGet();
                        return "SHOULD-NOT-RUN";
                    }
                });
        Assert.assertTrue(r2.replayed);
        Assert.assertEquals("RESP-1", r2.responseJson);
        Assert.assertEquals(1, calls.get());

        // 不同 payload 复用 key -> 冲突
        try {
            idemService.execute("S1", "K1", "{\"id\":2}", new java.util.function.Supplier<String>() {
                public String get() {
                    return "X";
                }
            });
            Assert.fail("不同请求内容复用幂等键应冲突");
        } catch (BpmIdempotencyService.ConflictException e) {
            Assert.assertTrue(e.getMessage().contains("不同"));
        }
        // 同 key 不同租户互相独立
        Assert.assertEquals("T2", idemService.execute("S2", "K1", "{\"id\":2}",
                new java.util.function.Supplier<String>() {
                    public String get() {
                        return "T2";
                    }
                }).responseJson);

        // 失败释放 key，可重试；重试成功结果缓存
        try {
            idemService.execute("S1", "K2", "p", new java.util.function.Supplier<String>() {
                public String get() {
                    throw new IllegalStateException("boom");
                }
            });
            Assert.fail("预期异常抛出");
        } catch (IllegalStateException expected) {
            Assert.assertEquals("boom", expected.getMessage());
        }
        Assert.assertEquals("OK", idemService.execute("S1", "K2", "p", new java.util.function.Supplier<String>() {
            public String get() {
                return "OK";
            }
        }).responseJson);

        // 未传 key 不缓存，直接执行
        final AtomicInteger raw = new AtomicInteger(0);
        idemService.execute("S1", null, "x", new java.util.function.Supplier<String>() {
            public String get() {
                return "R" + raw.incrementAndGet();
            }
        });
        idemService.execute("S1", "", "x", new java.util.function.Supplier<String>() {
            public String get() {
                return "R" + raw.incrementAndGet();
            }
        });
        Assert.assertEquals(2, raw.get());
    }

    @Test
    public void idempotencyConcurrentSameKeyExecutesOnce() throws Exception {
        final AtomicInteger executions = new AtomicInteger(0);
        final CountDownLatch ready = new CountDownLatch(8);
        final CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<BpmIdempotencyService.IdempotencyResult>> futures =
                new ArrayList<Future<BpmIdempotencyService.IdempotencyResult>>();
        for (int i = 0; i < 8; i++) {
            futures.add(pool.submit(new java.util.concurrent.Callable<BpmIdempotencyService.IdempotencyResult>() {
                public BpmIdempotencyService.IdempotencyResult call() throws Exception {
                    ready.countDown();
                    go.await(2, TimeUnit.SECONDS);
                    return idemService.execute("S1", "CONC-1", "{\"task\":\"T1\"}",
                            new java.util.function.Supplier<String>() {
                                public String get() {
                                    int n = executions.incrementAndGet();
                                    try {
                                        Thread.sleep(80L);
                                    } catch (InterruptedException ignore) {
                                        Thread.currentThread().interrupt();
                                    }
                                    return "R-" + n;
                                }
                            });
                }
            }));
        }
        Assert.assertTrue(ready.await(2, TimeUnit.SECONDS));
        go.countDown();
        int replayed = 0;
        for (Future<BpmIdempotencyService.IdempotencyResult> f : futures) {
            BpmIdempotencyService.IdempotencyResult r = f.get(5, TimeUnit.SECONDS);
            Assert.assertEquals("R-1", r.responseJson);
            if (r.replayed) {
                replayed++;
            }
        }
        pool.shutdownNow();
        Assert.assertEquals(1, executions.get());
        Assert.assertEquals(7, replayed);
    }

    @Test
    public void idempotencyExpiredResultCanBeReprocessed() throws Exception {
        final AtomicInteger calls = new AtomicInteger(0);
        java.util.function.Supplier<String> supplier = new java.util.function.Supplier<String>() {
            public String get() {
                return "V" + calls.incrementAndGet();
            }
        };
        Assert.assertEquals("V1", idemService.execute("S1", "EXP", "p", supplier).responseJson);
        mapper.idem.get("S1|EXP").put("expires_at", new Date(System.currentTimeMillis() - 1000L));
        Assert.assertEquals("V2", idemService.execute("S1", "EXP", "p", supplier).responseJson);
        Assert.assertEquals(2, calls.get());
    }

    @Test
    public void timeoutScanIsClusterIdempotentUnderConcurrency() throws Exception {
        final InMemoryBpmTimeoutMapper timeoutMapper = new InMemoryBpmTimeoutMapper();
        final SyncNotifier notifier = new SyncNotifier();
        BpmTimeoutServiceImpl service = new BpmTimeoutServiceImpl(timeoutMapper,
                new BpmTimeoutServiceImplTest.FakeGateway(), new BpmTimeoutServiceImplTest.FakeResolver(),
                new RecordingBpmAuditService(),
                new ArrayList<com.cxt.api.timeout.BpmTimeoutNotifier>(Collections.singletonList(notifier)));
        BpmTimeoutModels.TaskRegisterRequest r = new BpmTimeoutModels.TaskRegisterRequest();
        r.taskId = "T-CONC";
        r.assignee = "U1";
        r.dueHours = 1D;
        r.remindEnabled = Boolean.TRUE;
        r.remindMaxCount = 1;
        // 固定到 7 天前 10:00（工作日工作时段），避免在非工作时段运行时超时时间落到未来导致用例受时钟影响
        r.startAt = java.time.LocalDateTime.now().minusDays(7).withHour(10).withMinute(0).withSecond(0).withNano(0)
                .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        service.registerTask("S1", r);

        final BpmTimeoutModels.ScanRequest scanReq = new BpmTimeoutModels.ScanRequest();
        scanReq.now = System.currentTimeMillis();
        final BpmTimeoutServiceImpl finalService = service;
        ExecutorService pool = Executors.newFixedThreadPool(4);
        List<Future<BpmTimeoutModels.ScanResult>> futures = new ArrayList<Future<BpmTimeoutModels.ScanResult>>();
        for (int i = 0; i < 4; i++) {
            futures.add(pool.submit(new java.util.concurrent.Callable<BpmTimeoutModels.ScanResult>() {
                public BpmTimeoutModels.ScanResult call() {
                    return finalService.scan(scanReq);
                }
            }));
        }
        int totalReminded = 0;
        int skipped = 0;
        for (Future<BpmTimeoutModels.ScanResult> f : futures) {
            BpmTimeoutModels.ScanResult res = f.get(5, TimeUnit.SECONDS);
            totalReminded += res.reminded;
            if (res.skipped) {
                skipped++;
            }
        }
        pool.shutdownNow();
        Assert.assertEquals(1, totalReminded);
        Assert.assertEquals(1, notifier.sent.size());
        Assert.assertTrue(skipped >= 1);
    }

    @Test
    public void submitToUsesClusterLockInsteadOfJvmSynchronized() throws Exception {
        String src = new String(Files.readAllBytes(sourcePath("src/main/java/com/cxt/service/impl/ProcServiceImpl.java")),
                StandardCharsets.UTF_8);
        Assert.assertFalse("submitTo 不应再使用 JVM synchronized 锁",
                src.contains("synchronized (PROCESS_DEFINITION_LOCK)"));
        Assert.assertTrue(src.contains("clusterLockService.lockBlocking(clusterLockKey"));
        Assert.assertTrue(src.contains("clusterLockService.unlock(clusterLockKey, clusterLockOwner)"));
        String mapperSrc = new String(Files.readAllBytes(
                sourcePath("src/main/java/com/cxt/dao/mapper/ProcInstMapper.java")), StandardCharsets.UTF_8);
        Assert.assertTrue("存在任务行锁 FOR UPDATE", mapperSrc.contains("ACT_ID_") || mapperSrc.contains("ACT_RU_TASK")
                && mapperSrc.contains("FOR UPDATE"));
        Assert.assertTrue("存在实例根锁 FOR UPDATE", mapperSrc.contains("ACT_RU_EXECUTION") && mapperSrc.contains("FOR UPDATE"));
    }

    private static java.nio.file.Path sourcePath(String rel) {
        java.nio.file.Path dir = Paths.get("").toAbsolutePath();
        for (int i = 0; i < 6 && dir != null; i++, dir = dir.getParent()) {
            java.nio.file.Path direct = dir.resolve(rel);
            if (Files.exists(direct)) {
                return direct;
            }
            java.nio.file.Path nested = dir.resolve("bpm-api").resolve(rel);
            if (Files.exists(nested)) {
                return nested;
            }
        }
        throw new IllegalStateException("无法定位源文件: " + rel + " (cwd=" + Paths.get("").toAbsolutePath() + ")");
    }

    static class SyncNotifier implements com.cxt.api.timeout.BpmTimeoutNotifier {
        final List<BpmTimeoutModels.Notification> sent = new ArrayList<BpmTimeoutModels.Notification>();

        public synchronized void notify(BpmTimeoutModels.Notification notification) {
            sent.add(notification);
        }
    }

    public static class InMemoryConcurrencyMapper implements BpmConcurrencyMapper {
        final Map<String, Map<String, Object>> locks = new LinkedHashMap<String, Map<String, Object>>();
        final Map<String, Map<String, Object>> idem = new LinkedHashMap<String, Map<String, Object>>();

        private static String ik(String sys, String key) {
            return sys + "|" + key;
        }

        public synchronized int updateClusterLock(String lockKey, String ownerId, Date leaseUntil, Date now) {
            Map<String, Object> l = locks.get(lockKey);
            if (l == null) {
                return 0;
            }
            Date until = (Date) l.get("lease_until");
            boolean free = l.get("owner_id") == null || until == null || until.before(now);
            if (!free) {
                return 0;
            }
            l.put("owner_id", ownerId);
            l.put("lease_until", leaseUntil);
            l.put("updated_at", now);
            return 1;
        }

        public synchronized int insertClusterLock(String lockKey, String ownerId, Date leaseUntil, Date now) {
            if (locks.containsKey(lockKey)) {
                throw new DuplicateKeyException("bpm_cluster_lock PK");
            }
            Map<String, Object> l = new LinkedHashMap<String, Object>();
            l.put("lock_key", lockKey);
            l.put("owner_id", ownerId);
            l.put("lease_until", leaseUntil);
            l.put("updated_at", now);
            locks.put(lockKey, l);
            return 1;
        }

        public synchronized int deleteClusterLock(String lockKey, String ownerId) {
            Map<String, Object> l = locks.get(lockKey);
            if (l == null || !ownerId.equals(l.get("owner_id"))) {
                return 0;
            }
            locks.remove(lockKey);
            return 1;
        }

        public synchronized Map<String, Object> selectIdempotency(String systemCode, String key) {
            Map<String, Object> r = idem.get(ik(systemCode, key));
            return r == null ? null : new LinkedHashMap<String, Object>(r);
        }

        public synchronized int insertIdempotency(Map<String, Object> record) {
            String k = ik(String.valueOf(record.get("system_code")), String.valueOf(record.get("idempotency_key")));
            if (idem.containsKey(k)) {
                throw new DuplicateKeyException("bpm_idempotency_key PK");
            }
            idem.put(k, new LinkedHashMap<String, Object>(record));
            return 1;
        }

        public synchronized int reclaimIdempotency(String systemCode, String key, Date now, Date expiresAt) {
            Map<String, Object> r = idem.get(ik(systemCode, key));
            if (r == null || !((Date) r.get("expires_at")).before(now)) {
                return 0;
            }
            r.put("status", "PROCESSING");
            r.put("response_json", null);
            r.put("expires_at", expiresAt);
            r.put("updated_at", now);
            return 1;
        }

        public synchronized int completeIdempotency(String systemCode, String key, String responseJson,
                                                   Date expiresAt, Date now) {
            Map<String, Object> r = idem.get(ik(systemCode, key));
            if (r == null) {
                return 0;
            }
            r.put("status", "COMPLETED");
            r.put("response_json", responseJson);
            r.put("expires_at", expiresAt);
            r.put("updated_at", now);
            return 1;
        }

        public synchronized int deleteIdempotency(String systemCode, String key) {
            Map<String, Object> r = idem.get(ik(systemCode, key));
            if (r == null || !"PROCESSING".equals(r.get("status"))) {
                return 0;
            }
            idem.remove(ik(systemCode, key));
            return 1;
        }

        public synchronized List<Map<String, Object>> selectIdempotencyList(String systemCode, int limit) {
            List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
            for (Map<String, Object> r : idem.values()) {
                if (systemCode == null || systemCode.equals(r.get("system_code"))) {
                    if (out.size() < limit) {
                        out.add(new LinkedHashMap<String, Object>(r));
                    }
                }
            }
            return out;
        }
    }
}




