package jp.tyokore.kenkoku.infrastructure.country;

import java.sql.Connection;
import java.sql.SQLException;

final class CountrySchema {
    private CountrySchema() {}

    static void create(Connection connection) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS countries (
                    id INTEGER PRIMARY KEY CHECK(id > 0),
                    name VARCHAR(255) NOT NULL UNIQUE,
                    deleted INTEGER NOT NULL DEFAULT 0 CHECK(deleted IN (0, 1))
                )
                """);
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS country_kings (
                    country_id INTEGER NOT NULL REFERENCES countries(id) ON DELETE CASCADE,
                    player_uuid VARCHAR(36) NOT NULL,
                    PRIMARY KEY (country_id, player_uuid)
                )
                """);
        }
        jp.tyokore.kenkoku.infrastructure.territory.TerritoryRepository.createSchema(connection);
    }

    static void createInvitations(Connection connection) throws SQLException {
        create(connection);
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS country_invitations (
                    country_id INTEGER NOT NULL REFERENCES countries(id),
                    invitee_uuid VARCHAR(36) NOT NULL,
                    inviter_uuid VARCHAR(36) NOT NULL,
                    created_at BIGINT NOT NULL,
                    expires_at BIGINT NOT NULL,
                    PRIMARY KEY (country_id, invitee_uuid)
                )
                """);
        }
    }

    static void createHistory(Connection connection) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS nationality_history (
                    player_uuid VARCHAR(36) NOT NULL,
                    country_id INTEGER NOT NULL,
                    left_at BIGINT NOT NULL
                )
                """);
        }
    }
}
