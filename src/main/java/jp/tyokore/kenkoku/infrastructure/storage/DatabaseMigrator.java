package jp.tyokore.kenkoku.infrastructure.storage;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Copies every table of a source store into a target store once.
 * It refuses to touch a target table that already holds rows, so a wrong
 * source can never overwrite live data.
 */
public final class DatabaseMigrator {
    private DatabaseMigrator() {}

    public record Report(int tables, long rows) {}

    public static Report copy(JdbcStore source, JdbcStore target) throws SQLException {
        return source.execute(sourceConnection -> target.transaction(targetConnection -> {
            var tables = tables(sourceConnection);
            for (String table : tables) {
                if (!exists(targetConnection, table)) continue;
                long rows = count(targetConnection, table);
                if (rows > 0) {
                    throw new IllegalStateException("移行先の " + table + " に既にデータがあります（"
                            + rows + "件）。中止しました。");
                }
            }
            int copiedTables = 0;
            long copiedRows = 0;
            for (String table : tables) {
                if (!exists(targetConnection, table)) continue;
                copiedRows += copyTable(sourceConnection, targetConnection, table);
                copiedTables++;
            }
            return new Report(copiedTables, copiedRows);
        }));
    }

    private static List<String> tables(Connection connection) throws SQLException {
        var tables = new ArrayList<String>();
        try (var result = connection.getMetaData().getTables(null, null, "%", new String[] {"TABLE"})) {
            while (result.next()) {
                String name = result.getString("TABLE_NAME");
                // SQLite keeps its bookkeeping tables in the same namespace.
                if (!name.startsWith("sqlite_")) tables.add(name);
            }
        }
        return tables;
    }

    private static boolean exists(Connection connection, String table) throws SQLException {
        try (var result = connection.getMetaData().getTables(connection.getCatalog(), null, table,
                new String[] {"TABLE"})) {
            return result.next();
        }
    }

    private static long count(Connection connection, String table) throws SQLException {
        try (var statement = connection.createStatement();
                var result = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            result.next();
            return result.getLong(1);
        }
    }

    private static long copyTable(Connection source, Connection target, String table) throws SQLException {
        try (var select = source.createStatement();
                var result = select.executeQuery("SELECT * FROM " + table)) {
            var meta = result.getMetaData();
            int columns = meta.getColumnCount();
            var names = new StringBuilder();
            var marks = new StringBuilder();
            for (int i = 1; i <= columns; i++) {
                if (i > 1) {
                    names.append(", ");
                    marks.append(", ");
                }
                names.append(meta.getColumnName(i));
                marks.append('?');
            }
            String insertSql = "INSERT INTO " + table + " (" + names + ") VALUES (" + marks + ")";
            long rows = 0;
            try (var insert = target.prepareStatement(insertSql)) {
                while (result.next()) {
                    for (int i = 1; i <= columns; i++) insert.setObject(i, result.getObject(i));
                    insert.addBatch();
                    rows++;
                }
                insert.executeBatch();
            }
            return rows;
        }
    }
}
