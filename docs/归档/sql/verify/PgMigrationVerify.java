import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;

/** 使用嵌入式 PostgreSQL 17 验证 B-08 PG 迁移脚本全新执行与重复执行幂等。 */
public class PgMigrationVerify {
    public static void main(String[] args) throws Exception {
        Path dir = Paths.get(args.length > 0 ? args[0]
                : "D:/workspace/lo-bpm/bpm-api/src/main/resources/db/migration/postgresql");
        List<String> files = Arrays.asList(
                "V1__b01_auth_tenant.sql", "V2__b02_identity.sql", "V3__b04_timeout.sql",
                "V4__b05_events.sql", "V5__b06_definition.sql", "V6__b07_concurrency.sql");
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start();
             Connection c = pg.getPostgresDatabase().getConnection()) {
            c.setAutoCommit(true);
            for (int pass = 1; pass <= 2; pass++) {
                for (String f : files) {
                    String sql = new String(Files.readAllBytes(dir.resolve(f)), StandardCharsets.UTF_8);
                    StringBuilder sb = new StringBuilder();
                    for (String line : sql.split("\\r?\\n")) {
                        String t = line.trim();
                        if (t.isEmpty() || t.startsWith("--")) {
                            continue;
                        }
                        sb.append(line).append('\n');
                    }
                    try (Statement st = c.createStatement()) {
                        for (String stmt : sb.toString().split(";")) {
                            if (!stmt.trim().isEmpty()) {
                                st.execute(stmt);
                            }
                        }
                    }
                    System.out.println("PASS pass" + pass + " " + f);
                }
            }
            try (Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery(
                         "select count(*) from information_schema.tables where table_schema='public' and table_name like 'bpm_%'")) {
                rs.next();
                int count = rs.getInt(1);
                System.out.println("PG_BPM_TABLES=" + count);
                if (count != 18) {
                    throw new IllegalStateException("expected 18 bpm tables, got " + count);
                }
            }
        }
    }
}