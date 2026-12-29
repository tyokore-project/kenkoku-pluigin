package jp.tyokore.kenkoku.infrastructure.storage;

import java.sql.SQLException;
import java.util.Locale;

/** Driver-independent classification of common SQL errors. */
public final class SqlErrors {
    private SqlErrors() {}

    /** True when the error means the column already exists (a race with another creator). */
    public static boolean isDuplicateColumn(SQLException error) {
        for (SQLException e = error; e != null; e = e.getNextException()) {
            // 42S21/1060: MySQL, 42701: PostgreSQL; SQLite reports only the message.
            if ("42S21".equals(e.getSQLState()) || "42701".equals(e.getSQLState()) || e.getErrorCode() == 1060) {
                return true;
            }
            String message = e.getMessage();
            if (message != null && message.toLowerCase(Locale.ROOT).contains("duplicate column")) return true;
        }
        return false;
    }
}
