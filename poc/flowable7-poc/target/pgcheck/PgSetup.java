import java.sql.*;
public class PgSetup {
    public static void main(String[] args) throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:postgresql://localhost:55432/postgres", "postgres", "postgres"); Statement s = c.createStatement()) {
            s.execute("CREATE TABLE IF NOT EXISTS act_system (id INTEGER PRIMARY KEY, sysName VARCHAR(64), sysCode VARCHAR(32), datastatus VARCHAR(4))");
            s.execute("INSERT INTO act_system (id, sysName, sysCode, datastatus) VALUES (1,'默认系统','DEFAULT','1') ON CONFLICT (id) DO NOTHING");
            s.execute("CREATE TABLE IF NOT EXISTS model_detail (id SERIAL PRIMARY KEY, modelid VARCHAR(64), creuserid VARCHAR(20), moduserid VARCHAR(20), systemid INTEGER, depstatus VARCHAR(4), datastatus VARCHAR(4))");
            s.execute("CREATE TABLE IF NOT EXISTS act_hi_ispass (taskid VARCHAR(64), ispass INTEGER)");
            System.out.println("PG_LEGACY_READY");
        }
    }
}
