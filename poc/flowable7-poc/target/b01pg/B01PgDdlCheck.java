import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/** 一次性验证 B-01 PostgreSQL DDL：建表、索引、幂等、基本读写。 */
public class B01PgDdlCheck {
    public static void main(String[] args) throws Exception {
        String ddlFile = args[0];
        List<String> lines = Files.readAllLines(Paths.get(ddlFile), StandardCharsets.UTF_8);
        int start = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).trim().startsWith("-- PostgreSQL")) {
                start = i + 1;
                break;
            }
        }
        if (start < 0) {
            throw new IllegalStateException("未找到 PostgreSQL 段");
        }
        StringBuilder sql = new StringBuilder();
        for (int i = start; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.trim().startsWith("--")) {
                String body = line.trim().substring(2).trim();
                if (!body.isEmpty() && !body.matches("[=-]+")) {
                    sql.append(body).append('\n');
                }
            } else if (!line.trim().isEmpty()) {
                sql.append(line).append('\n');
            }
        }
        List<String> statements = new ArrayList<String>();
        for (String part : sql.toString().split(";")) {
            if (!part.trim().isEmpty()) {
                statements.add(part.trim());
            }
        }
        System.out.println("PG statements=" + statements.size());

        EmbeddedPostgres pg = EmbeddedPostgres.builder().setPort(0).start();
        String url = pg.getJdbcUrl("postgres", "postgres");
        try (Connection conn = DriverManager.getConnection(url, "postgres", "postgres")) {
            for (int round = 1; round <= 2; round++) {
                try (Statement st = conn.createStatement()) {
                    for (String s : statements) {
                        st.execute(s);
                    }
                }
                System.out.println("DDL round " + round + " OK");
            }
            try (Statement st = conn.createStatement()) {
                int tables = 0;
                try (ResultSet rs = st.executeQuery("SELECT table_name FROM information_schema.tables WHERE table_schema='public' AND table_name IN ('bpm_system','bpm_api_token','bpm_api_audit_log') ORDER BY table_name")) {
                    while (rs.next()) {
                        tables++;
                        System.out.println("TABLE=" + rs.getString(1));
                    }
                }
                if (tables != 3) {
                    throw new IllegalStateException("expected 3 tables, got " + tables);
                }
                int indexes = 0;
                try (ResultSet rs = st.executeQuery("SELECT indexname FROM pg_indexes WHERE schemaname='public' AND tablename IN ('bpm_system','bpm_api_token','bpm_api_audit_log')")) {
                    while (rs.next()) {
                        indexes++;
                        System.out.println("INDEX=" + rs.getString(1));
                    }
                }
                if (indexes != 12) {
                    throw new IllegalStateException("expected 12 indexes (3 pk + 9 secondary), got " + indexes);
                }
            }
            Timestamp now = new Timestamp(System.currentTimeMillis());
            try (PreparedStatement ps = conn.prepareStatement("INSERT INTO bpm_system (id, system_code, system_name, process_category, status, app_key, app_secret_hash, allowed_scopes, token_ttl_minutes, created_by, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)")) {
                ps.setString(1, "pg-sys-1");
                ps.setString(2, "PG_SYS");
                ps.setString(3, "PG 测试系统");
                ps.setString(4, "PG_SYS");
                ps.setString(5, "ENABLED");
                ps.setString(6, "AKPG00000000000001");
                ps.setString(7, "pbkdf2sha256$100000$salt$hash");
                ps.setString(8, "*");
                ps.setInt(9, 60);
                ps.setString(10, "ADMIN");
                ps.setTimestamp(11, now);
                ps.setTimestamp(12, now);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement("INSERT INTO bpm_api_token (id, system_code, token_type, token_prefix, token_hash, scopes, status, created_by, created_at) VALUES (?,?,?,?,?,?,?,?,?)")) {
                ps.setString(1, "pg-tok-1");
                ps.setString(2, "PG_SYS");
                ps.setString(3, "STATIC");
                ps.setString(4, "bpm_st_pg");
                ps.setString(5, "0000000000000000000000000000000000000000000000000000000000000001");
                ps.setString(6, "*");
                ps.setString(7, "ACTIVE");
                ps.setString(8, "ADMIN");
                ps.setTimestamp(9, now);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement("INSERT INTO bpm_api_audit_log (id, system_code, token_id, action, target, result, request_uri, request_method, client_ip, detail, created_at) VALUES (?,?,?,?,?,?,?,?,?,?,?)")) {
                ps.setString(1, "pg-aud-1");
                ps.setString(2, "PG_SYS");
                ps.setString(3, "pg-tok-1");
                ps.setString(4, "API_ACCESS");
                ps.setString(5, "/api/v1/auth/me");
                ps.setString(6, "SUCCESS");
                ps.setString(7, "/api/v1/auth/me");
                ps.setString(8, "GET");
                ps.setString(9, "127.0.0.1");
                ps.setString(10, "status=200");
                ps.setTimestamp(11, now);
                ps.executeUpdate();
            }
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT s.system_code, t.token_type, a.action FROM bpm_system s JOIN bpm_api_token t ON t.system_code=s.system_code JOIN bpm_api_audit_log a ON a.system_code=s.system_code WHERE s.id='pg-sys-1'")) {
                if (!rs.next() || !"PG_SYS".equals(rs.getString(1)) || !"STATIC".equals(rs.getString(2)) || !"API_ACCESS".equals(rs.getString(3))) {
                    throw new IllegalStateException("joined select failed");
                }
                System.out.println("JOIN_ROW=" + rs.getString(1) + "|" + rs.getString(2) + "|" + rs.getString(3));
            }
            try (Statement st = conn.createStatement()) {
                boolean dupRejected = false;
                try {
                    st.executeUpdate("INSERT INTO bpm_system (id, system_code, system_name, process_category, app_key, app_secret_hash) VALUES ('pg-sys-2','PG_SYS','dup','PG_SYS','AKDUP','h')");
                } catch (Exception e) {
                    dupRejected = true;
                    System.out.println("UNIQUE_CONSTRAINT_OK=" + e.getMessage().split("\\n")[0]);
                }
                if (!dupRejected) {
                    throw new IllegalStateException("unique constraint on system_code not enforced");
                }
            }
            try (Statement st = conn.createStatement()) {
                st.executeUpdate("DELETE FROM bpm_api_audit_log WHERE id='pg-aud-1'");
                st.executeUpdate("DELETE FROM bpm_api_token WHERE id='pg-tok-1'");
                st.executeUpdate("DELETE FROM bpm_system WHERE id='pg-sys-1'");
            }
            System.out.println("PG_DDL_ALL_PASS");
        } finally {
            pg.close();
        }
    }
}