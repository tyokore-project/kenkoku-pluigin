package jp.tyokore.kenkoku.infrastructure.trade;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;

/**
 * The minimal processing state left after an uncertain trade outcome.
 * A pending entry blocks a retry of the same player and trade until it is
 * resolved, so a committed payment is never settled twice. It is not an edit
 * history of the definitions.
 */
public final class TradeRecovery {
    public record Pending(UUID player, int tradeId, String reason) {
        public Pending {
            Objects.requireNonNull(player);
            if (tradeId <= 0) throw new IllegalArgumentException("Trade ID must be positive");
            if (reason == null || reason.isBlank()) throw new IllegalArgumentException("Reason is required");
        }
    }

    private final JdbcStore store;

    public TradeRecovery(JdbcStore store) throws SQLException {
        this.store = Objects.requireNonNull(store);
        store.execute(connection -> {
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS trade_recovery (
                        player_uuid VARCHAR(36) NOT NULL,
                        trade_id INTEGER NOT NULL CHECK(trade_id > 0),
                        reason TEXT NOT NULL,
                        PRIMARY KEY (player_uuid, trade_id)
                    )
                    """);
            }
            return null;
        });
    }

    /** Records an unsettled outcome; repeating it keeps one row and the latest reason. */
    public void markPending(UUID player, int tradeId, String reason) throws SQLException {
        var pending = new Pending(player, tradeId, reason);
        store.execute(connection -> {
            try (var statement = connection.prepareStatement(
                    "INSERT INTO trade_recovery (player_uuid, trade_id, reason) VALUES (?, ?, ?)"
                            + store.dialect().upsert("player_uuid, trade_id", "reason = excluded.reason"))) {
                statement.setString(1, pending.player().toString());
                statement.setInt(2, pending.tradeId());
                statement.setString(3, pending.reason());
                statement.executeUpdate();
            }
            return null;
        });
    }

    public boolean isPending(UUID player, int tradeId) throws SQLException {
        Objects.requireNonNull(player);
        return store.execute(connection -> {
            try (var statement = connection.prepareStatement(
                    "SELECT 1 FROM trade_recovery WHERE player_uuid = ? AND trade_id = ?")) {
                statement.setString(1, player.toString());
                statement.setInt(2, tradeId);
                try (var result = statement.executeQuery()) {
                    return result.next();
                }
            }
        });
    }

    public List<Pending> pending() throws SQLException {
        return store.execute(connection -> {
            var entries = new ArrayList<Pending>();
            try (var statement = connection.createStatement();
                    var result = statement.executeQuery(
                            "SELECT player_uuid, trade_id, reason FROM trade_recovery ORDER BY player_uuid, trade_id")) {
                while (result.next()) {
                    entries.add(new Pending(UUID.fromString(result.getString(1)), result.getInt(2), result.getString(3)));
                }
            }
            return entries;
        });
    }

    public List<Integer> pendingIds(UUID player) throws SQLException {
        return store.execute(connection -> {
            var ids = new ArrayList<Integer>();
            try (var query = connection.prepareStatement(
                    "SELECT trade_id FROM trade_recovery WHERE player_uuid = ? ORDER BY trade_id")) {
                query.setString(1, player.toString());
                try (var rows = query.executeQuery()) {
                    while (rows.next()) ids.add(rows.getInt(1));
                }
            }
            return ids;
        });
    }

    public void resolve(UUID player, int tradeId) throws SQLException {
        Objects.requireNonNull(player);
        store.execute(connection -> {
            try (var statement = connection.prepareStatement(
                    "DELETE FROM trade_recovery WHERE player_uuid = ? AND trade_id = ?")) {
                statement.setString(1, player.toString());
                statement.setInt(2, tradeId);
                statement.executeUpdate();
            }
            return null;
        });
    }
}
