package com.alwarp.storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.regex.Pattern;

public final class LandmarkServerMigration {
    private static final Pattern SERVER_ID = Pattern.compile("[a-zA-Z0-9\\p{IsHan}_.-]{1,50}");

    private LandmarkServerMigration() {}

    public static boolean validId(String id) {
        return id != null && SERVER_ID.matcher(id).matches();
    }

    static int count(Connection connection, String table, String from) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM " + table + " WHERE LOWER(server_name)=LOWER(?)")) {
            statement.setString(1, from);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? result.getInt(1) : 0;
            }
        }
    }

    static int move(Connection connection, String table, String from, String to, Integer expectedCount) throws SQLException {
        if (!validId(from) || !validId(to) || from.equalsIgnoreCase(to)) {
            throw new IllegalArgumentException("Invalid server migration");
        }
        connection.setAutoCommit(false);
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE " + table + " SET server_name=?, updated_at=updated_at WHERE LOWER(server_name)=LOWER(?)")) {
            statement.setString(1, to);
            statement.setString(2, from);
            int changed = statement.executeUpdate();
            if (expectedCount != null && changed != expectedCount) {
                connection.rollback();
                return -1;
            }
            connection.commit();
            return changed;
        } catch (SQLException | RuntimeException exception) {
            try {
                connection.rollback();
            } catch (SQLException rollbackFailure) {
                exception.addSuppressed(rollbackFailure);
            }
            throw exception;
        }
    }
}
