package com.cxt.api.migration;

import org.flywaydb.core.Flyway;
import org.junit.Assert;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * B-08 双库迁移脚本一致性 / 去方言守卫测试。
 */
public class BpmMigrationScriptsTest {
    private static final List<String> FILES = Arrays.asList(
            "V1__b01_auth_tenant.sql", "V2__b02_identity.sql", "V3__b04_timeout.sql",
            "V4__b05_events.sql", "V5__b06_definition.sql", "V6__b07_concurrency.sql",
            "V10__single_schema_legacy_tables.sql");

    private static String read(String path) throws Exception {
        InputStream in = BpmMigrationScriptsTest.class.getResourceAsStream(path);
        Assert.assertNotNull("缺少迁移脚本: " + path, in);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[1024];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        in.close();
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    @Test
    public void bothDialectsHaveSameVersionedScripts() throws Exception {
        for (String f : FILES) {
            String mysql = read("/db/migration/mysql/" + f);
            String pg = read("/db/migration/postgresql/" + f);
            Assert.assertTrue(f + " MySQL 脚本为空", mysql.trim().length() > 200);
            Assert.assertTrue(f + " PG 脚本为空", pg.trim().length() > 150);
            Assert.assertTrue(f + " MySQL 应使用 IF NOT EXISTS", mysql.contains("CREATE TABLE IF NOT EXISTS"));
            Assert.assertTrue(f + " PG 应使用 IF NOT EXISTS", pg.contains("CREATE TABLE IF NOT EXISTS"));
        }
    }

    @Test
    public void dialectGuardsRejectCrossDialectSyntax() throws Exception {
        for (String f : FILES) {
            String mysql = read("/db/migration/mysql/" + f);
            String pg = read("/db/migration/postgresql/" + f);
            // MySQL 脚本不能含 PG 专属索引语法（MySQL 不支持 CREATE INDEX IF NOT EXISTS）
            Assert.assertFalse(f + " MySQL 含 CREATE INDEX IF NOT EXISTS",
                    mysql.toUpperCase().contains("CREATE INDEX IF NOT EXISTS"));
            Assert.assertFalse(f + " MySQL 残留命令行注释 DDL", mysql.contains("-- CREATE TABLE"));
            // PG 脚本不能含 MySQL 方言
            Assert.assertFalse(f + " PG 含 ENGINE=", pg.toUpperCase().contains("ENGINE = INNODB") || pg.toUpperCase().contains("ENGINE=INNODB"));
            Assert.assertFalse(f + " PG 含 COMMENT 列注释", pg.contains("COMMENT '"));
            Assert.assertFalse(f + " PG 含 TINYINT", pg.toUpperCase().contains("TINYINT"));
            Assert.assertFalse(f + " PG 含 LONGTEXT", pg.toUpperCase().contains("LONGTEXT"));
            Assert.assertFalse(f + " PG 含 DATETIME", pg.toUpperCase().contains("DATETIME"));
            // PG 脚本不应还是注释态
            for (String line : pg.split("\n")) {
                Assert.assertFalse(f + " PG 含未解注释语句: " + line,
                        line.trim().startsWith("-- CREATE TABLE") || line.trim().startsWith("-- CREATE INDEX"));
            }
        }
    }

    @Test
    public void pgScriptsCoverAllBusinessTables() throws Exception {
        List<String> expected = Arrays.asList(
                "bpm_system", "bpm_api_token", "bpm_api_audit_log",
                "bpm_identity_config", "bpm_identity_resolve_log",
                "bpm_work_calendar", "bpm_task_timeout", "bpm_timeout_event", "bpm_scheduler_lease",
                "bpm_outbox_event", "bpm_webhook_subscription", "bpm_webhook_delivery",
                "bpm_notify_template", "bpm_notify_log", "bpm_external_call_log",
                "bpm_process_definition_meta", "bpm_cluster_lock", "bpm_idempotency_key");
        StringBuilder all = new StringBuilder();
        for (String f : FILES) {
            all.append(read("/db/migration/postgresql/" + f)).append('\n');
        }
        for (String t : expected) {
            Assert.assertTrue("PG 脚本缺少表: " + t,
                    all.toString().contains("CREATE TABLE IF NOT EXISTS " + t));
        }
        // 统计 PG 建表数量不少于 18 张
        int count = 0;
        int idx = 0;
        String s = all.toString();
        while ((idx = s.indexOf("CREATE TABLE IF NOT EXISTS", idx)) >= 0) {
            count++;
            idx += 10;
        }
        Assert.assertTrue("PG 建表数量应 >= 18，实际 " + count, count >= 18);
    }

    @Test
    public void flywayApiAvailable() {
        Flyway flyway = Flyway.configure().load();
        Assert.assertNotNull(flyway);
        Assert.assertEquals("org.flywaydb.core.Flyway", flyway.getClass().getName());
    }
}