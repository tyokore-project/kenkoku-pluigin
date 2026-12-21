package jp.tyokore.kenkoku.infrastructure.point;

import java.sql.Connection;
import java.sql.SQLException;

final class PointSchema {
    private PointSchema() {}

    static void create(Connection connection) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS teleport_points (
                    id INTEGER PRIMARY KEY CHECK(id > 0),
                    name VARCHAR(255) NOT NULL UNIQUE,
                    world VARCHAR(255) NOT NULL,
                    dimension VARCHAR(255) NOT NULL,
                    x REAL NOT NULL,
                    y REAL NOT NULL,
                    z REAL NOT NULL,
                    yaw REAL NOT NULL,
                    pitch REAL NOT NULL,
                    country_id INTEGER CHECK(country_id > 0),
                    fee BIGINT NOT NULL DEFAULT 0
                )
                """);
            try {
                statement.executeUpdate("ALTER TABLE teleport_points ADD COLUMN fee BIGINT NOT NULL DEFAULT 0");
            } catch (SQLException e) {
                if (!jp.tyokore.kenkoku.infrastructure.storage.SqlErrors.isDuplicateColumn(e)) throw e;
            }
        }
    }
}
