package jp.tyokore.kenkoku.infrastructure.npc;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import jp.tyokore.kenkoku.infrastructure.storage.SqlDialect;

final class NpcDefinitionSchema {
    private NpcDefinitionSchema() {}

    static void create(Connection connection, SqlDialect dialect) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS npcs (
                    id INTEGER PRIMARY KEY CHECK(id > 0),
                    name VARCHAR(255) NOT NULL UNIQUE,
                    type TEXT NOT NULL,
                    skin TEXT,
                    level INTEGER NOT NULL CHECK(level BETWEEN 1 AND 5),
                    profession TEXT,
                    point_radius DOUBLE PRECISION,
                    distance_pricing INTEGER CHECK(distance_pricing IN (0, 1)),
                    base_fee BIGINT CHECK(base_fee >= 0),
                    per_block DOUBLE PRECISION CHECK(per_block >= 0),
                    rank_step BIGINT CHECK(rank_step >= 0)
                )""");
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS trades (
                    id INTEGER PRIMARY KEY CHECK(id > 0),
                    title TEXT NOT NULL,
                    type TEXT NOT NULL,
                    currency_cost BIGINT NOT NULL CHECK(currency_cost >= 0),
                    currency_reward BIGINT NOT NULL CHECK(currency_reward >= 0),
                    completion_limit INTEGER CHECK(completion_limit > 0)
                )""");
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS trade_cost_items (
                    trade_id INTEGER NOT NULL REFERENCES trades(id) ON DELETE CASCADE,
                    position INTEGER NOT NULL CHECK(position >= 0),
                    item_key TEXT NOT NULL,
                    amount INTEGER NOT NULL CHECK(amount > 0),
                    PRIMARY KEY (trade_id, position)
                )""");
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS trade_reward_items (
                    trade_id INTEGER NOT NULL REFERENCES trades(id) ON DELETE CASCADE,
                    position INTEGER NOT NULL CHECK(position >= 0),
                    item_key TEXT NOT NULL,
                    amount INTEGER NOT NULL CHECK(amount > 0),
                    PRIMARY KEY (trade_id, position)
                )""");
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS npc_offers (
                    npc_id INTEGER NOT NULL REFERENCES npcs(id) ON DELETE CASCADE,
                    slot INTEGER NOT NULL CHECK(slot >= 0),
                    trade_id INTEGER NOT NULL REFERENCES trades(id),
                    view_item_id TEXT NOT NULL,
                    view_name TEXT,
                    inline INTEGER NOT NULL CHECK(inline IN (0, 1)),
                    PRIMARY KEY (npc_id, slot)
                )""");
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS definition_ids (
                    identity VARCHAR(255) PRIMARY KEY,
                    definition_id INTEGER NOT NULL CHECK(definition_id > 0)
                )""");
            addColumnIfMissing(connection, statement, "npc_offers", "view_name", "TEXT");
            addColumnIfMissing(connection, statement, "npcs", "point_radius", "DOUBLE PRECISION");
            addColumnIfMissing(connection, statement, "npcs", "distance_pricing", "INTEGER");
            addColumnIfMissing(connection, statement, "npcs", "base_fee", "BIGINT");
            addColumnIfMissing(connection, statement, "npcs", "per_block", "DOUBLE PRECISION");
            addColumnIfMissing(connection, statement, "npcs", "rank_step", "BIGINT");
        }
    }

    private static void addColumnIfMissing(Connection connection, java.sql.Statement statement, String table,
            String column, String definition) throws SQLException {
        if (hasColumn(connection, table, column)) return;
        try {
            statement.executeUpdate("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        } catch (SQLException e) {
            // Metadata lookup is driver-dependent and may miss the column; a duplicate-column error means it exists.
            if (!isDuplicateColumn(e)) throw e;
        }
    }

    private static boolean hasColumn(Connection connection, String table, String column) throws SQLException {
        var metaData = connection.getMetaData();
        String catalog = catalogOf(connection);
        String schema = schemaOf(connection);
        // How catalog/schema are interpreted varies by driver (MySQL catalog, PostgreSQL schema, SQLite nulls).
        Set<String> scopes = new LinkedHashSet<>();
        String[][] candidates = {{catalog, schema}, {catalog, null}, {null, schema}};
        for (String tableName : java.util.List.of(table, table.toUpperCase(Locale.ROOT))) {
            for (String[] scope : candidates) {
                if (!scopes.add(tableName + "\0" + scope[0] + "\0" + scope[1])) continue;
                try (var columns = metaData.getColumns(scope[0], scope[1], tableName, null)) {
                    while (columns.next()) {
                        if (column.equalsIgnoreCase(columns.getString("COLUMN_NAME"))) return true;
                    }
                }
            }
        }
        return false;
    }

    private static String catalogOf(Connection connection) {
        try {
            return connection.getCatalog();
        } catch (SQLException e) {
            return null;
        }
    }

    private static String schemaOf(Connection connection) {
        try {
            return connection.getSchema();
        } catch (SQLException e) {
            return null;
        }
    }

    static boolean isDuplicateColumn(SQLException error) {
        return jp.tyokore.kenkoku.infrastructure.storage.SqlErrors.isDuplicateColumn(error);
    }
}
