package jp.tyokore.kenkoku.infrastructure.country;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;

/**
 * Keep every membership that a player left. This is player history, not a
 * record of settings edits, and rows are never deleted with a country.
 */
public final class NationalityHistoryRepository {
    public record Entry(UUID player, int countryId, long leftAt) {
        public Entry {
            Objects.requireNonNull(player);
            if (countryId <= 0) throw new IllegalArgumentException("Country ID must be positive");
        }
    }

    private final JdbcStore store;

    public NationalityHistoryRepository(JdbcStore store) throws SQLException {
        this.store = Objects.requireNonNull(store);
        store.execute(connection -> {
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS nationality_history (
                        player_uuid VARCHAR(36) NOT NULL,
                        country_id INTEGER NOT NULL,
                        left_at BIGINT NOT NULL
                    )
                    """);
            }
            return null;
        });
    }

    public void record(UUID player, int countryId, long leftAt) throws SQLException {
        var entry = new Entry(player, countryId, leftAt);
        store.execute(connection -> {
            try (var statement = connection.prepareStatement(
                    "INSERT INTO nationality_history (player_uuid, country_id, left_at) VALUES (?, ?, ?)")) {
                statement.setString(1, entry.player().toString());
                statement.setInt(2, entry.countryId());
                statement.setLong(3, entry.leftAt());
                statement.executeUpdate();
            }
            return null;
        });
    }

    public List<Entry> entries(UUID player) throws SQLException {
        Objects.requireNonNull(player);
        return query("SELECT player_uuid, country_id, left_at FROM nationality_history WHERE player_uuid = ? "
                + "ORDER BY left_at", statement -> statement.setString(1, player.toString()));
    }

    public List<Entry> entriesByCountry(int countryId) throws SQLException {
        if (countryId <= 0) throw new IllegalArgumentException("Country ID must be positive");
        return query("SELECT player_uuid, country_id, left_at FROM nationality_history WHERE country_id = ? "
                + "ORDER BY left_at", statement -> statement.setInt(1, countryId));
    }

    private interface Binder {
        void bind(java.sql.PreparedStatement statement) throws SQLException;
    }

    private List<Entry> query(String sql, Binder binder) throws SQLException {
        return store.execute(connection -> {
            var entries = new ArrayList<Entry>();
            try (var statement = connection.prepareStatement(sql)) {
                binder.bind(statement);
                try (var result = statement.executeQuery()) {
                    while (result.next()) {
                        entries.add(new Entry(UUID.fromString(result.getString(1)), result.getInt(2), result.getLong(3)));
                    }
                }
            }
            return entries;
        });
    }
}
