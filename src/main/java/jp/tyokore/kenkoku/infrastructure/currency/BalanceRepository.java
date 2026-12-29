package jp.tyokore.kenkoku.infrastructure.currency;

import jp.tyokore.kenkoku.domain.currency.AmountValidator;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.point.PointSchema;
import jp.tyokore.kenkoku.infrastructure.treasury.TreasuryRepository;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import jp.tyokore.kenkoku.infrastructure.storage.SqlDialect;

public final class BalanceRepository {
    private final JdbcStore store;

    public jp.tyokore.kenkoku.infrastructure.treasury.WalletAccounts wallets() {
        return new jp.tyokore.kenkoku.infrastructure.treasury.WalletAccounts(store);
    }

    public BalanceRepository(JdbcStore store) throws SQLException {
        this.store = Objects.requireNonNull(store);
        store.execute(connection -> {
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS balances (
                        player_uuid VARCHAR(36) PRIMARY KEY,
                        amount BIGINT NOT NULL CHECK(amount >= 0)
                    )""");
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS quest_counts (
                        player_uuid VARCHAR(36) NOT NULL,
                        trade_id INTEGER NOT NULL CHECK(trade_id > 0),
                        completions INTEGER NOT NULL CHECK(completions > 0),
                        PRIMARY KEY (player_uuid, trade_id)
                    )""");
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
            initialize(connection, player, store.dialect());
            return null;
        });
    }

    private static void initialize(Connection connection, UUID player, SqlDialect dialect) throws SQLException {
        try (var statement = connection.prepareStatement(
                dialect.insertIgnoringDuplicates("INSERT INTO balances VALUES (?, 0)"))) {
            statement.setString(1, player.toString());
            statement.executeUpdate();
        }
    }

    public void set(UUID player, long amount) throws SQLException {
        Objects.requireNonNull(player);
        AmountValidator.requireNonNegative(amount);
        store.execute(connection -> {
            try (var statement = connection.prepareStatement(
                    "INSERT INTO balances VALUES (?, ?)" + store.dialect().upsert("player_uuid", "amount = excluded.amount"))) {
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
        if (amount == 0) return true;
        boolean mysql = store.dialect() == SqlDialect.MYSQL;
        return store.execute(connection -> {
            String sql = mysql
                    ? "INSERT INTO balances VALUES (?, ?) ON DUPLICATE KEY UPDATE amount = IF(amount <= ?, amount + VALUES(amount), amount)"
                    : "INSERT INTO balances VALUES (?, ?) ON CONFLICT(player_uuid) DO UPDATE SET amount = balances.amount + excluded.amount WHERE balances.amount <= ?";
            try (var statement = connection.prepareStatement(sql)) {
                statement.setString(1, player.toString());
                statement.setLong(2, amount);
                statement.setLong(3, Long.MAX_VALUE - amount);
                int rows = statement.executeUpdate();
                // MySQL reports 1 for an insert, 2 for an update and 0 for an unchanged row.
                return mysql ? rows != 0 : rows == 1;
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

    public boolean settleFare(UUID payer, TeleportPoint point, long total, long share) throws SQLException {
        if (share <= 0 || share > total) throw new IllegalArgumentException("Invalid destination fee");
        return store.transaction(connection -> {
            PointSchema.lock(connection, store.dialect());
            int country;
            try (var sql = connection.prepareStatement("""
                    SELECT country_id FROM teleport_points
                    WHERE name = ? AND world = ? AND dimension = ? AND x = ? AND y = ? AND z = ?
                    """)) {
                sql.setString(1, point.name());
                sql.setString(2, point.world());
                sql.setString(3, point.dimension());
                sql.setDouble(4, point.x());
                sql.setDouble(5, point.y());
                sql.setDouble(6, point.z());
                try (var rows = sql.executeQuery()) {
                    if (!rows.next()) return false;
                    country = rows.getInt(1);
                }
            }
            // Use the same lock order as treasury transfers: country, treasury, payer.
            if (country > 0) new TreasuryRepository(store).receiveFare(connection, payer, country, share);
            if (!settleOn(connection, store.dialect(), payer, total, 0))
                throw new IllegalArgumentException("残高が不足しています。");
            return true;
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
        } catch (JdbcStore.UncertainTransactionException failure) {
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
                // Acquire the write lock before reading the count, including across connections.
                initialize(connection, player, store.dialect());
                if (questCount(connection, player, tradeId) >= limit) return QuestSettlement.LIMIT_REACHED;
                if (!applySettlement(connection, player, cost, reward)) return QuestSettlement.BALANCE_REJECTED;
                // PostgreSQL needs the target row qualified; SQLite and MySQL reject that form.
                String increment = store.dialect() == SqlDialect.POSTGRESQL
                        ? "completions = quest_counts.completions + 1" : "completions = completions + 1";
                try (var statement = connection.prepareStatement(
                        "INSERT INTO quest_counts (player_uuid, trade_id, completions) VALUES (?, ?, 1)"
                                + store.dialect().upsert("player_uuid, trade_id", increment))) {
                    statement.setString(1, player.toString());
                    statement.setInt(2, tradeId);
                    // MySQL reports 2 for a changed update, so only zero rows is a failure.
                    if (statement.executeUpdate() < 1) throw new SQLException("Quest completion was not saved");
                }
                return QuestSettlement.SETTLED;
            });
        } catch (JdbcStore.UncertainTransactionException failure) {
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

    public static boolean settleOn(Connection connection, SqlDialect dialect, UUID player, long cost, long reward)
            throws SQLException {
        AmountValidator.requireNonNegative(cost);
        AmountValidator.requireNonNegative(reward);
        initialize(connection, player, dialect);
        return applySettlement(connection, player, cost, reward);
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
