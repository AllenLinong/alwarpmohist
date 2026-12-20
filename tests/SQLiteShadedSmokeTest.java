import java.sql.DriverManager;

/** Run after packaging: java -cp target/ALwarp-1.4.5-shaded.jar tests/SQLiteShadedSmokeTest.java */
class SQLiteShadedSmokeTest {
    public static void main(String[] args) throws Exception {
        Class.forName("org.sqlite.JDBC");
        try (var connection = DriverManager.getConnection("jdbc:sqlite::memory:");
             var statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE landmarks (name TEXT, price REAL)");
            try (var insert = connection.prepareStatement("INSERT INTO landmarks VALUES (?, ?)")) {
                insert.setString(1, "测试地标");
                insert.setDouble(2, 12.5);
                if (insert.executeUpdate() != 1) {
                    throw new AssertionError("SQLite insert failed");
                }
            }
            try (var rows = statement.executeQuery("SELECT name, price FROM landmarks")) {
                if (!rows.next() || !"测试地标".equals(rows.getString(1))
                        || rows.getDouble(2) != 12.5 || rows.next()) {
                    throw new AssertionError("SQLite query failed");
                }
            }
        }
        System.out.println("Shaded SQLite JNI and database access passed");
    }
}
