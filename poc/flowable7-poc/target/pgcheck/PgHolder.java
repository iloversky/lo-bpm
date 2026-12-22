import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.sql.*;
public class PgHolder {
    public static void main(String[] args) throws Exception {
        EmbeddedPostgres pg = EmbeddedPostgres.builder().setPort(55432).start();
        try (Connection c = DriverManager.getConnection("jdbc:postgresql://localhost:55432/postgres", "postgres", "postgres")) {
            try (Statement s = c.createStatement()) {
                s.execute("CREATE TABLE IF NOT EXISTS sa_user (id VARCHAR(64) PRIMARY KEY, username VARCHAR(64), password VARCHAR(100), usernum VARCHAR(64))");
                s.execute("INSERT INTO sa_user (id, username, password, usernum) VALUES ('1','ADMIN','admin','1') ON CONFLICT (id) DO NOTHING");
            }
        }
        System.out.println("PG_READY url=" + pg.getJdbcUrl("postgres", "postgres"));
        System.out.flush();
        Thread.currentThread().join();
    }
}
