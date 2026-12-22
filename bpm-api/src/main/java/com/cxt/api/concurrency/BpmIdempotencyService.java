package com.cxt.api.concurrency;

import com.cxt.api.mapper.BpmConcurrencyMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * B-07 Idempotency-Key 幂等执行器：同租户同 Key 同请求内容只执行一次，重放返回首次结果；
 * 不同请求内容复用 Key 报冲突；处理中并发请求短暂等待结果；执行失败释放 Key 允许重试。
 */
@Service
public class BpmIdempotencyService {
    public static class ConflictException extends RuntimeException {
        public ConflictException(String message) {
            super(message);
        }
    }

    public static class IdempotencyResult {
        public final boolean replayed;
        public final String responseJson;

        public IdempotencyResult(boolean replayed, String responseJson) {
            this.replayed = replayed;
            this.responseJson = responseJson;
        }
    }

    public final BpmConcurrencyMapper mapper;
    private long waitMillis = 2000L;
    private int ttlHours = 24;

    public BpmIdempotencyService(BpmConcurrencyMapper mapper) {
        this.mapper = mapper;
    }

    public void setWaitMillis(long waitMillis) {
        this.waitMillis = waitMillis;
    }

    public void setTtlHours(int ttlHours) {
        this.ttlHours = ttlHours;
    }

    public IdempotencyResult execute(String systemCode, String idempotencyKey, String payloadJson,
                                     Supplier<String> action) {
        if (systemCode == null || systemCode.trim().isEmpty()) {
            throw new IllegalArgumentException("systemCode 不能为空");
        }
        if (action == null) {
            throw new IllegalArgumentException("action 不能为空");
        }
        if (idempotencyKey == null || idempotencyKey.trim().isEmpty()) {
            return new IdempotencyResult(false, action.get());
        }
        String key = idempotencyKey.trim();
        if (key.length() > 160) {
            throw new IllegalArgumentException("Idempotency-Key 长度不能超过 160");
        }
        String hash = sha256(payloadJson == null ? "" : payloadJson);
        long deadline = System.currentTimeMillis() + waitMillis;
        Date now;
        while (true) {
            now = new Date();
            Map<String, Object> rec = mapper.selectIdempotency(systemCode, key);
            if (rec == null) {
                Map<String, Object> row = new LinkedHashMap<String, Object>();
                row.put("idempotency_key", key);
                row.put("system_code", systemCode);
                row.put("request_hash", hash);
                row.put("status", "PROCESSING");
                row.put("response_json", null);
                row.put("expires_at", new Date(now.getTime() + ttlHours * 3600000L));
                row.put("created_at", now);
                row.put("updated_at", now);
                try {
                    mapper.insertIdempotency(row);
                    break;
                } catch (DuplicateKeyException dup) {
                    continue;
                }
            }
            String storedHash = String.valueOf(rec.get("request_hash"));
            if (!hash.equals(storedHash)) {
                throw new ConflictException("Idempotency-Key 已用于不同的请求内容");
            }
            Date expiresAt = asDate(rec.get("expires_at"));
            boolean expired = expiresAt != null && expiresAt.before(now);
            if ("COMPLETED".equals(rec.get("status"))) {
                if (!expired) {
                    return new IdempotencyResult(true, rec.get("response_json") == null ? null
                            : String.valueOf(rec.get("response_json")));
                }
                if (mapper.reclaimIdempotency(systemCode, key, now,
                        new Date(now.getTime() + ttlHours * 3600000L)) > 0) {
                    break;
                }
                continue;
            }
            if ("PROCESSING".equals(rec.get("status"))) {
                if (expired && mapper.reclaimIdempotency(systemCode, key, now,
                        new Date(now.getTime() + ttlHours * 3600000L)) > 0) {
                    break;
                }
                if (System.currentTimeMillis() >= deadline) {
                    throw new ConflictException("相同 Idempotency-Key 的请求正在处理中，请稍后重试");
                }
                try {
                    Thread.sleep(20L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new ConflictException("等待幂等请求结果被中断");
                }
            }
        }
        // 当前线程已抢占 PROCESSING，执行真实业务
        try {
            String response = action.get();
            Date done = new Date();
            mapper.completeIdempotency(systemCode, key, response,
                    new Date(done.getTime() + ttlHours * 3600000L), done);
            return new IdempotencyResult(false, response);
        } catch (RuntimeException e) {
            mapper.deleteIdempotency(systemCode, key);
            throw e;
        } catch (Error e) {
            mapper.deleteIdempotency(systemCode, key);
            throw e;
        }
    }

    public List<Map<String, Object>> list(String systemCode, int limit) {
        return mapper.selectIdempotencyList(systemCode, limit <= 0 ? 100 : Math.min(limit, 500));
    }

    private static Date asDate(Object v) {
        if (v instanceof Date) {
            return (Date) v;
        }
        if (v instanceof Number) {
            return new Date(((Number) v).longValue());
        }
        return null;
    }

    public static String sha256(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}