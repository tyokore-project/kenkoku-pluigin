package jp.tyokore.kenkoku.infrastructure.currency;

import jp.tyokore.kenkoku.domain.currency.AmountValidator;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.storage.SqliteStore;

public final class BalanceRepository {
    private final SqliteStore store;

    public BalanceRepository(SqliteStore store) throws SQLException {
        this.store = Objects.requireNonNull(store);
        store.execute(connection -> {
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS balances (
                        player_uuid TEXT PRIMARY KEY,
                        amount INTEGER NOT NULL CHECK(amount >= 0)
                    ) STRICT
                    """);
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS quest_counts (
                        player_uuid TEXT NOT NULL,
                        trade_id INTEGER NOT NULL CHECK(trade_id > 0),
                        completions INTEGER NOT NULL CHECK(completions > 0),
                        PRIMARY KEY (player_uuid, trade_id)
                    ) STRICT
                    """);
            }
            return null;
        });
    }

    public long get(UUID player) throws SQLException {
        Objects.requireNonNull(player);
        return store.execute(connection -> {
            try (var statement = connection.prepareStatement("SELECT amount FROM balances WHERE player_uuid = ?")) {
                statement.setString(1, player.toString());
                try (var result = statement.executeQuery()) {
                    return result.next() ? result.getLong(1) : 0L;
                }
            }
        });
    }

    public void initialize(UUID player) throws SQLException {
        Objects.requireNonNull(player);
        store.execute(connection -> {
            initialize(connection, player);
            return null;
        });
    }

    private static void initialize(Connection connection, UUID player) throws SQLException {
        try (var statement = connection.prepareStatement("INSERT INTO balances VALUES (?, 0) ON CONFLICT DO NOTHING")) {
            statement.setString(1, player.toString());
            statement.executeUpdate();
        }
    }

    public void set(UUID player, long amount) throws SQLException {
        Objects.requireNonNull(player);
        AmountValidator.requireNonNegative(amount);
        store.execute(connection -> {
            try (var statement = connection.prepareStatement("""
                    INSERT INTO balances VALUES (?, ?)
                    ON CONFLICT(player_uuid) DO UPDATE SET amount = excluded.amount
                    """)) {
                statement.setString(1, player.toString());
                statement.setLong(2, amount);
                statement.executeUpdate();
            }
            return null;
        });
    }

    public boolean deposit(UUID player, long amount) throws SQLException {
        Objects.requireNonNull(player);
        AmountValidator.requireNonNegative(amount);
        return store.execute(connection -> {
            try (var statement = connection.prepareStatement("""
                    INSERT INTO balances VALUES (?, ?)
                    ON CONFLICT(player_uuid) DO UPDATE SET amount = balances.amount + excluded.amount
                    WHERE balances.amount <= ?
                    """)) {
                statement.setString(1, player.toString());
                statement.setLong(2, amount);
                statement.setLong(3, Long.MAX_VALUE - amount);
                return statement.executeUpdate() == 1;
            }
        });
    }

    public boolean withdraw(UUID player, long amount) throws SQLException {
        Objects.requireNonNull(player);
        AmountValidator.requireNonNegative(amount);
        return store.execute(connection -> {
            if (amount == 0) return true;
            try (var statement = connection.prepareStatement("""
                    UPDATE balances SET amount = amount - ? WHERE player_uuid = ? AND amount >= ?
                    """)) {
                statement.setLong(1, amount);
                statement.setString(2, player.toString());
                statement.setLong(3, amount);
                return statement.executeUpdate() == 1;
            }
        });
    }

    public static final class SettlementUncertainException extends SQLException {
        public SettlementUncertainException(Throwable cause) {
            super("Trade settlement outcome is uncertain; reconcile before retrying", cause);
        }
    }

    public boolean settle(UUID player, long cost, long reward) throws SQLException {
        Objects.requireNonNull(player);
        AmountValidator.requireNonNegative(cost);
        AmountValidator.requireNonNegative(reward);
        initialize(player);
        try {
            return store.transaction(connection -> applySettlement(connection, player, cost, reward));
        } catch (SqliteStore.UncertainTransactionException failure) {
            throw new SettlementUncertainException(failure);
        }
    }

    public enum QuestSettlement { SETTLED, BALANCE_REJECTED, LIMIT_REACHED }

    public int questCount(UUID player, int tradeId) throws SQLException {
        Objects.requireNonNull(player);
        if (tradeId <= 0) throw new IllegalArgumentException("Trade ID must be positive");
        return store.execute(connection -> questCount(connection, player, tradeId));
    }

    public QuestSettlement settleQuest(UUID player, int tradeId, int limit, long cost, long reward) throws SQLException {
        Objects.requireNonNull(player);
        if (tradeId <= 0 || limit <= 0) throw new IllegalArgumentException("Invalid quest ID or limit");
        AmountValidator.requireNonNegative(cost);
        AmountValidator.requireNonNegative(reward);
        try {
            return store.transaction(connection -> {
                // Acquire the write lock before reading the count, including across SQLite connections.
                initialize(connection, player);
                if (questCount(connection, player, tradeId) >= limit) return QuestSettlement.LIMIT_REACHED;
                if (!applySettlement(connection, player, cost, reward)) return QuestSettlement.BALANCE_REJECTED;
                try (var statement = connection.prepareStatement("""
                        INSERT INTO quest_counts (player_uuid, trade_id, completions) VALUES (?, ?, 1)
                        ON CONFLICT(player_uuid, trade_id) DO UPDATE SET completions = completions + 1
                        """)) {
                    statement.setString(1, player.toString());
                    statement.setInt(2, tradeId);
                    if (statement.executeUpdate() != 1) throw new SQLException("Quest completion was not saved");
                }
                return QuestSettlement.SETTLED;
            });
        } catch (SqliteStore.UncertainTransactionException failure) {
            throw new SettlementUncertainException(failure);
        }
    }

    private static int questCount(Connection connection, UUID player, int tradeId) throws SQLException {
        try (var statement = connection.prepareStatement(
                "SELECT completions FROM quest_counts WHERE player_uuid = ? AND trade_id = ?")) {
            statement.setString(1, player.toString());
            statement.setInt(2, tradeId);
            try (var result = statement.executeQuery()) {
                return result.next() ? result.getInt(1) : 0;
            }
        }
    }

    private static boolean applySettlement(Connection connection, UUID player, long cost, long reward) throws SQLException {
        try (var statement = connection.prepareStatement("""
                UPDATE balances SET amount = amount - ? + ?
                WHERE player_uuid = ? AND amount >= ? AND amount - ? <= ?
                """)) {
            statement.setLong(1, cost);
            statement.setLong(2, reward);
            statement.setString(3, player.toString());
            statement.setLong(4, cost);
            statement.setLong(5, cost);
            statement.setLong(6, Long.MAX_VALUE - reward);
            return statement.executeUpdate() == 1;
        }
    }
}
