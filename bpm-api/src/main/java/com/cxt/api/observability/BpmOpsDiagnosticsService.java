package com.cxt.api.observability;

import com.cxt.api.event.BpmExternalCallLogger;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * B-09 运维诊断服务：数据库/迁移健康检查、指标聚合、审计查询。
 */
@Service
public class BpmOpsDiagnosticsService {
    private final JdbcTemplate jdbcTemplate;
    private final Flyway flyway;
    private final BpmMetricsService metricsService;
    private final BpmExternalCallLogger externalCallLogger;

    public BpmOpsDiagnosticsService(@Autowired(required = false) JdbcTemplate jdbcTemplate,
                                    @Autowired(required = false) Flyway flyway,
                                    BpmMetricsService metricsService,
                                    @Autowired(required = false) BpmExternalCallLogger externalCallLogger) {
        this.jdbcTemplate = jdbcTemplate;
        this.flyway = flyway;
        this.metricsService = metricsService;
        this.externalCallLogger = externalCallLogger;
    }

    public Map<String, Object> health() {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        Map<String, Object> db = new LinkedHashMap<String, Object>();
        boolean up = false;
        long start = System.currentTimeMillis();
        try {
            if (jdbcTemplate == null) {
                throw new IllegalStateException("JdbcTemplate 未装配");
            }
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            up = true;
            db.put("status", "UP");
            if (jdbcTemplate.getDataSource() != null) {
                java.sql.Connection c = jdbcTemplate.getDataSource().getConnection();
                try {
                    db.put("product", c.getMetaData().getDatabaseProductName());
                    db.put("version", c.getMetaData().getDatabaseProductVersion());
                } finally {
                    c.close();
                }
            }
        } catch (Exception e) {
            db.put("status", "DOWN");
            db.put("error", e.getClass().getSimpleName());
        }
        db.put("latencyMs", System.currentTimeMillis() - start);
        out.put("database", db);
        Map<String, Object> migration = new LinkedHashMap<String, Object>();
        try {
            if (flyway == null) {
                migration.put("status", "DISABLED");
            } else {
                migration.put("status", "UP");
                MigrationInfo current = flyway.info().current();
                migration.put("currentVersion", current == null || current.getVersion() == null ? "none" : current.getVersion().getVersion());
                migration.put("applied", flyway.info().applied().length);
                migration.put("pending", flyway.info().pending().length);
            }
        } catch (Exception e) {
            migration.put("status", "ERROR");
            migration.put("error", e.getClass().getSimpleName());
        }
        out.put("migration", migration);
        out.put("status", up && !"ERROR".equals(migration.get("status")) && !"DOWN".equals(migration.get("status")) ? "UP" : "DOWN");
        out.put("traceId", BpmTraceContext.currentTraceId());
        out.put("time", System.currentTimeMillis());
        return out;
    }

    public Map<String, Object> metrics() {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("http", metricsService.snapshot());
        out.put("externalCalls", externalCallLogger == null ? new LinkedHashMap<String, Object>() : externalCallLogger.snapshotMetrics());
        return out;
    }

    public List<Map<String, Object>> audit(String systemCode, String action, int limit) {
        int safeLimit = limit <= 0 ? 50 : Math.min(limit, 200);
        StringBuilder sql = new StringBuilder(
                "SELECT id, system_code, token_id, action, target, result, request_uri, request_method, client_ip, detail, created_at "
                        + "FROM bpm_api_audit_log WHERE 1=1");
        List<Object> args = new ArrayList<Object>();
        if (systemCode != null && !systemCode.trim().isEmpty()) {
            sql.append(" AND system_code = ?");
            args.add(systemCode.trim());
        }
        if (action != null && !action.trim().isEmpty()) {
            sql.append(" AND action = ?");
            args.add(action.trim());
        }
        sql.append(" ORDER BY created_at DESC, id DESC LIMIT ?");
        args.add(safeLimit);
        if (jdbcTemplate == null) {
            return new ArrayList<Map<String, Object>>();
        }
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }
}