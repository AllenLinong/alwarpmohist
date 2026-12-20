package com.alwarp.storage;

import java.sql.DriverManager;

public class LandmarkServerMigrationSmokeTest {
    public static void main(String[] args) throws Exception {
        check(LandmarkServerMigration.validId("server-1"), "valid server ID");
        check(LandmarkServerMigration.validId("主城-生存_服.2"), "mixed Chinese server ID");
        check(LandmarkServerMigration.validId("𠮷".repeat(50)), "50 supplementary Han characters");
        check(!LandmarkServerMigration.validId("生".repeat(51)), "server ID too long");
        check(!LandmarkServerMigration.validId("server 1"), "invalid server ID");
        check(!LandmarkServerMigration.validId("主 城"), "Chinese ID with a space");
        check(!LandmarkServerMigration.validId("主城\n"), "Chinese ID with a newline");
        check(!LandmarkServerMigration.validId("主城🎮"), "Chinese ID with an emoji");
        try (var database = DriverManager.getConnection("jdbc:sqlite::memory:"); var sql = database.createStatement()) {
            sql.executeUpdate("CREATE TABLE landmarks (id INTEGER PRIMARY KEY, server_name TEXT, x INT, price INT, updated_at TEXT)");
            sql.executeUpdate("CREATE TABLE favorites (landmark_id INT REFERENCES landmarks(id))");
            sql.executeUpdate("INSERT INTO landmarks VALUES (1,'server',42,1500,'original'), (2,'Server',17,300,'original'), (3,'other',11,750,'original'), (4,'server1',19,500,'original')");
            sql.executeUpdate("INSERT INTO favorites VALUES (1)");
            check(LandmarkServerMigration.count(database, "landmarks", "server") == 2, "preview count");
            check(LandmarkServerMigration.move(database, "landmarks", "server", "server1", 1) == -1, "changed count aborts");
            check(LandmarkServerMigration.count(database, "landmarks", "server") == 2, "rollback keeps source rows");
            check(LandmarkServerMigration.move(database, "landmarks", "server", "server1", 2) == 2, "confirmed migration");
            check(LandmarkServerMigration.count(database, "landmarks", "server") == 0, "source rows moved");
            check(LandmarkServerMigration.count(database, "landmarks", "server1") == 3, "destination rows preserved");
            check(LandmarkServerMigration.count(database, "landmarks", "other") == 1, "unrelated server preserved");
            try (var result = sql.executeQuery("SELECT x, price, updated_at FROM landmarks JOIN favorites ON favorites.landmark_id=landmarks.id WHERE id=1")) {
                check(result.next() && result.getInt(1) == 42 && result.getInt(2) == 1500
                        && "original".equals(result.getString(3)), "landmark data and favorite preserved");
            }
            check(LandmarkServerMigration.move(database, "landmarks", "server1", "server2", null) == 3, "automatic local migration");
            sql.executeUpdate("INSERT INTO landmarks VALUES (5,'生存服-A',6,0,'original'), (6,'生存服-a',7,0,'original'), (7,'生存服-A2',8,0,'original'), (8,'新区-𠮷',9,0,'original')");
            check(LandmarkServerMigration.count(database, "landmarks", "生存服-a") == 2, "Chinese preview count");
            check(LandmarkServerMigration.move(database, "landmarks", "生存服-a", "新区-𠮷", 2) == 2, "confirmed Chinese migration");
            check(LandmarkServerMigration.count(database, "landmarks", "生存服-a") == 0, "Chinese source rows moved");
            check(LandmarkServerMigration.count(database, "landmarks", "新区-𠮷") == 3, "Chinese destination rows preserved");
            check(LandmarkServerMigration.count(database, "landmarks", "生存服-A2") == 1, "similar Chinese ID preserved");
        }
        System.out.println("Server migration preview, rollback, and row preservation passed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
