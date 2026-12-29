package jp.tyokore.kenkoku.infrastructure.currency;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;

/**
 * Guards one banknote operation per player while its outcome is unknown.
 * A retry of the same kind is refused until the pending entry is resolved, so
 * re-execution cannot deposit the same value twice. States that cannot be
 * guaranteed stay recorded for manual reconciliation instead of being retried.
 */
public final class BanknoteRecovery {
    public enum Kind { DEPOSIT, WITHDRAWAL }

    public record Pending(UUID player, Kind kind, long value, String currencyId, String currencyName) {
        public Pending(UUID player, Kind kind, long value) {
            this(player, kind, value, "G", "共通通貨");
        }
        public Pending {
            Objects.requireNonNull(player);
            Objects.requireNonNull(kind);
            if (value <= 0) throw new IllegalArgumentException("Value must be positive");
        }
    }

    private final JdbcStore store;

    public BanknoteRecovery(JdbcStore store) throws SQLException {
        this.store = Objects.requireNonNull(store);
        store.execute(connection -> {
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS banknote_recovery (
                        player_uuid VARCHAR(36) PRIMARY KEY,
                        kind VARCHAR(16) NOT NULL,
                        value BIGINT NOT NULL CHECK(value > 0)
                    )
                    """);
                for (String column : List.of("currency_id VARCHAR(36) NOT NULL DEFAULT 'G'",
                        "currency_name VARCHAR(128) NOT NULL DEFAULT '共通通貨'")) {
                    try {
                        statement.executeUpdate("ALTER TABLE banknote_recovery ADD COLUMN " + column);
                    } catch (SQLException e) {
                        if (!jp.tyokore.kenkoku.infrastructure.storage.SqlErrors.isDuplicateColumn(e)) throw e;
                    }
                }
            }
            return null;
        });
    }

    /**
     * Records the operation as pending. Returns false when one is already
     * pending for the player, which means it must not run again yet.
     */
    public boolean begin(UUID player, Kind kind, long value) throws SQLException {
        return begin(new Pending(player, kind, value));
    }

    public boolean begin(Pending pending) throws SQLException {
        return store.execute(connection -> {
            try (var statement = connection.prepareStatement(store.dialect().insertIgnoringDuplicates(
                    "INSERT INTO banknote_recovery (player_uuid, kind, value, currency_id, currency_name) VALUES (?, ?, ?, ?, ?)"))) {
                statement.setString(1, pending.player().toString());
                statement.setString(2, pending.kind().name());
                statement.setLong(3, pending.value());
                statement.setString(4, pending.currencyId());
                statement.setString(5, pending.currencyName());
                return statement.executeUpdate() > 0;
            }
        });
    }

    /** Clears the entry after the operation was confirmed. */
    public void complete(UUID player) throws SQLException {
        Objects.requireNonNull(player);
        store.execute(connection -> {
            try (var statement = connection.prepareStatement(
                    "DELETE FROM banknote_recovery WHERE player_uuid = ?")) {
                statement.setString(1, player.toString());
                statement.executeUpdate();
            }
            return null;
        });
    }

    public Optional<Pending> pending(UUID player) throws SQLException {
        Objects.requireNonNull(player);
        return store.execute(connection -> {
            try (var statement = connection.prepareStatement(
                    "SELECT kind, value, currency_id, currency_name FROM banknote_recovery WHERE player_uuid = ?")) {
                statement.setString(1, player.toString());
                try (var result = statement.executeQuery()) {
                    return result.next()
                            ? Optional.of(new Pending(player, Kind.valueOf(result.getString(1)), result.getLong(2), result.getString(3), result.getString(4)))
                            : Optional.empty();
                }
            }
        });
    }

    public List<Pending> all() throws SQLException {
        return store.execute(connection -> {
            var entries = new ArrayList<Pending>();
            try (var statement = connection.createStatement();
                    var result = statement.executeQuery(
                            "SELECT player_uuid, kind, value, currency_id, currency_name FROM banknote_recovery ORDER BY player_uuid")) {
                while (result.next()) {
                    entries.add(new Pending(UUID.fromString(result.getString(1)), Kind.valueOf(result.getString(2)),
                            result.getLong(3), result.getString(4), result.getString(5)));
                }
            }
            return entries;
        });
    }
}
