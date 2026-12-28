package jp.tyokore.kenkoku.infrastructure.country;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import jp.tyokore.kenkoku.infrastructure.storage.SqlDialect;

/** One active country membership per player. */
public final class NationalityRepository {
    private final JdbcStore store;

    public NationalityRepository(JdbcStore store) throws SQLException {
        this.store = Objects.requireNonNull(store);
        store.execute(connection -> {
            CountrySchema.create(connection);
            CountrySchema.createHistory(connection);
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS nationalities (
                        player_uuid VARCHAR(36) PRIMARY KEY,
                        country_id INTEGER NOT NULL REFERENCES countries(id)
                    )
                    """);
                String view = store.dialect() == SqlDialect.SQLITE
                        ? "CREATE VIEW IF NOT EXISTS " : "CREATE OR REPLACE VIEW ";
                statement.executeUpdate(view + """
                    country_organizations AS
                    SELECT DISTINCT id AS country_id, name, deleted FROM countries
                    """);
                statement.executeUpdate(view + """
                    country_organization_members AS
                    SELECT DISTINCT n.country_id, n.player_uuid,
                           CASE WHEN k.player_uuid IS NULL THEN 'member' ELSE 'host' END AS member_role
                    FROM nationalities n
                    JOIN countries c ON c.id = n.country_id AND c.deleted = 0
                    LEFT JOIN country_kings k ON k.country_id = n.country_id AND k.player_uuid = n.player_uuid
                    """);
            }
            return null;
        });
    }

    /** Assigns the player to a country; a player who already belongs somewhere is rejected. */
    public void assign(UUID player, int countryId) throws SQLException {
        Objects.requireNonNull(player);
        if (countryId <= 0) throw new IllegalArgumentException("Country ID must be positive");
        store.transaction(connection -> {
            if (!lockActiveCountry(connection, store.dialect(), countryId)) {
                throw new IllegalArgumentException("Country does not exist: " + countryId);
            }
            if (!insert(connection, store.dialect(), player, countryId)) {
                throw new IllegalArgumentException("Player already belongs to a country");
            }
            return null;
        });
    }

    static boolean lockActiveCountry(Connection connection, SqlDialect dialect, int countryId) throws SQLException {
        try (var check = connection.prepareStatement(
                "SELECT 1 FROM countries WHERE id = ? AND deleted = 0" + dialect.forUpdate())) {
            check.setInt(1, countryId);
            try (var result = check.executeQuery()) {
                return result.next();
            }
        }
    }

    static boolean insert(Connection connection, SqlDialect dialect, UUID player, int countryId) throws SQLException {
        try (var statement = connection.prepareStatement(dialect.insertIgnoringDuplicates(
                "INSERT INTO nationalities (player_uuid, country_id) VALUES (?, ?)"))) {
            statement.setString(1, player.toString());
            statement.setInt(2, countryId);
            return statement.executeUpdate() > 0;
        }
    }

    public void leave(UUID player) throws SQLException {
        leave(player, null);
    }

    public void leaveRecordingHistory(UUID player, long leftAt) throws SQLException {
        leave(player, leftAt);
    }

    private void leave(UUID player, Long leftAt) throws SQLException {
        Objects.requireNonNull(player);
        store.transaction(connection -> {
            var countryId = countryOf(connection, player);
            if (countryId.isEmpty()) return null;
            try (var check = connection.prepareStatement("""
                    SELECT 1 FROM country_kings k JOIN countries c ON c.id = k.country_id
                    WHERE k.player_uuid = ? AND c.deleted = 0
                    """)) {
                check.setString(1, player.toString());
                try (var rows = check.executeQuery()) {
                    if (rows.next()) throw new IllegalArgumentException(
                            "国王の国籍は解除できません。先に /kcountry king remove <国名> <プレイヤー> で解任してください。");
                }
            }
            if (leftAt != null) {
                try (var statement = connection.prepareStatement(
                        "INSERT INTO nationality_history (player_uuid, country_id, left_at) VALUES (?, ?, ?)")) {
                    statement.setString(1, player.toString());
                    statement.setInt(2, countryId.getAsInt());
                    statement.setLong(3, leftAt);
                    statement.executeUpdate();
                }
            }
            try (var statement = connection.prepareStatement("DELETE FROM nationalities WHERE player_uuid = ?")) {
                statement.setString(1, player.toString());
                statement.executeUpdate();
            }
            jp.tyokore.kenkoku.infrastructure.territory.GuestRepository.cancelPending(connection, player);
            return null;
        });
    }

    public OptionalInt countryOf(UUID player) throws SQLException {
        Objects.requireNonNull(player);
        return store.execute(connection -> countryOf(connection, player));
    }

    static OptionalInt countryOf(java.sql.Connection connection, UUID player) throws SQLException {
        try (var statement = connection.prepareStatement(
                "SELECT country_id FROM nationalities WHERE player_uuid = ?")) {
            statement.setString(1, player.toString());
            try (var result = statement.executeQuery()) {
                return result.next() ? OptionalInt.of(result.getInt(1)) : OptionalInt.empty();
            }
        }
    }

    public java.util.Map<UUID, Integer> memberships() throws SQLException {
        return store.execute(connection -> {
            var result = new java.util.HashMap<UUID, Integer>();
            try (var query = connection.prepareStatement("SELECT player_uuid, country_id FROM nationalities");
                 var rows = query.executeQuery()) {
                while (rows.next()) result.put(UUID.fromString(rows.getString(1)), rows.getInt(2));
            }
            return result;
        });
    }

    public List<UUID> members(int countryId) throws SQLException {
        if (countryId <= 0) throw new IllegalArgumentException("Country ID must be positive");
        return store.execute(connection -> {
            var members = new ArrayList<UUID>();
            try (var statement = connection.prepareStatement(
                    "SELECT player_uuid FROM nationalities WHERE country_id = ? ORDER BY player_uuid")) {
                statement.setInt(1, countryId);
                try (var result = statement.executeQuery()) {
                    while (result.next()) members.add(UUID.fromString(result.getString(1)));
                }
            }
            return members;
        });
    }
}
