package jp.tyokore.kenkoku.infrastructure.point;

import java.sql.Connection;
import java.sql.SQLException;
import jp.tyokore.kenkoku.infrastructure.storage.SqlDialect;

public final class PointSchema {
    private PointSchema() {}

    static void create(Connection connection, SqlDialect dialect) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS teleport_points (
                    id INTEGER PRIMARY KEY CHECK(id > 0),
                    name VARCHAR(255) NOT NULL UNIQUE,
                    world VARCHAR(255) NOT NULL,
                    dimension VARCHAR(255) NOT NULL,
                    x DOUBLE PRECISION NOT NULL,
                    y DOUBLE PRECISION NOT NULL,
                    z DOUBLE PRECISION NOT NULL,
                    yaw REAL NOT NULL,
                    pitch REAL NOT NULL,
                    country_id INTEGER CHECK(country_id > 0),
                    fee BIGINT NOT NULL DEFAULT 0
                )
                """);
            if (dialect == SqlDialect.POSTGRESQL) {
                try (var cols = connection.getMetaData().getColumns(null, connection.getSchema(), "teleport_points", "x")) {
                    if (cols.next() && cols.getInt("DATA_TYPE") == java.sql.Types.REAL) {
                        statement.executeUpdate("ALTER TABLE teleport_points ALTER COLUMN x TYPE DOUBLE PRECISION,"
                                + " ALTER COLUMN y TYPE DOUBLE PRECISION, ALTER COLUMN z TYPE DOUBLE PRECISION");
                    }
                }
            }
            createLock(connection);
            try {
                statement.executeUpdate("ALTER TABLE teleport_points ADD COLUMN owner_uuid VARCHAR(36)");
            } catch (SQLException e) {
                if (!jp.tyokore.kenkoku.infrastructure.storage.SqlErrors.isDuplicateColumn(e)) throw e;
            }
            try {
                statement.executeUpdate("ALTER TABLE teleport_points ADD COLUMN fee BIGINT NOT NULL DEFAULT 0");
            } catch (SQLException e) {
                if (!jp.tyokore.kenkoku.infrastructure.storage.SqlErrors.isDuplicateColumn(e)) throw e;
            }
        }
    }

    public static void createLock(Connection connection) throws SQLException {
        try (var sql = connection.createStatement()) {
            sql.executeUpdate("CREATE TABLE IF NOT EXISTS point_lock (id INTEGER PRIMARY KEY)");
        }
    }

    // Serialize placement even on empty plots where there is no territory row to lock.
    public static void lock(Connection connection, SqlDialect dialect)
            throws SQLException {
        try (var sql = connection.createStatement()) {
            sql.executeUpdate("INSERT INTO point_lock (id) VALUES (1)" + dialect.upsert("id", "id = excluded.id"));
        }
    }
}
