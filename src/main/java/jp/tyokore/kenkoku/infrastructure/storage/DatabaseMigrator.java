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

    public record Report(int tables, long rows, List<String> skippedTables) {
        public Report {
            skippedTables = List.copyOf(skippedTables);
        }
    }

    public static Report copy(JdbcStore source, JdbcStore target) throws SQLException {
        return source.execute(sourceConnection -> target.transaction(targetConnection -> {
            var sourceTables = tables(sourceConnection);
            var targetTables = tables(targetConnection);
            // Any existing row in the target means this is not a fresh migration.
            for (String table : targetTables) {
                long rows = count(targetConnection, table);
                if (rows > 0) {
                    throw new IllegalStateException("移行先の " + table + " に既にデータがあります（"
                            + rows + "件）。中止しました。");
                }
            }
            int copiedTables = 0;
            long copiedRows = 0;
            var skipped = new ArrayList<String>();
            for (String table : sourceTables) {
                if (!targetTables.contains(table)) {
                    skipped.add(table);
                    continue;
                }
                copiedRows += copyTable(sourceConnection, targetConnection, table);
                copiedTables++;
            }
            return new Report(copiedTables, copiedRows, skipped);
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
        // A currency references its issuer and a balance references its currency.
        tables.sort(java.util.Comparator.comparingInt(name -> switch (name) {
            case "currency_issuers" -> -2;
            case "currencies" -> -1;
            default -> 0;
        }));
        return tables;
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
