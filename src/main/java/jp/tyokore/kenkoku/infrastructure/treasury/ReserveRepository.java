package jp.tyokore.kenkoku.infrastructure.treasury;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import jp.tyokore.kenkoku.infrastructure.storage.SqlDialect;
import jp.tyokore.kenkoku.infrastructure.treasury.Treasury.Action;

public final class ReserveRepository {
    private final JdbcStore store;
    private final TreasuryRepository treasury;

    public ReserveRepository(JdbcStore store) {
        this.store = store;
        this.treasury = new TreasuryRepository(store);
    }

    public static void create(Connection connection) throws SQLException {
        try (var sql = connection.createStatement()) {
            sql.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS exchange_reserves (
                        org_id VARCHAR(36) PRIMARY KEY,
                        deposited BIGINT NOT NULL,
                        locked BIGINT NOT NULL
                    )
                    """);
        }
    }

    public Exchange.Reserve reserve(UUID actor, String org) throws SQLException {
        return store.transaction(connection -> {
            String id = TreasuryAccess.require(connection, store.dialect(), actor, org, Action.BALANCE);
            var current = read(connection, store.dialect(), id);
            return new Exchange.Reserve(current.deposited(), current.locked());
        });
    }

    public Exchange.Reserve transfer(UUID actor, String org, long amount, boolean deposit) throws SQLException {
        if (amount <= 0) throw new IllegalArgumentException("金額は正の整数で指定してください。");
        return store.transaction(connection -> {
            SqlDialect dialect = store.dialect();
            String id = TreasuryAccess.require(connection, dialect, actor, org, deposit ? Action.DEPOSIT : Action.WITHDRAW);
            var current = read(connection, dialect, id);
            long treasuryBalance = treasury.read(connection, id);
            long deposited = current.deposited();
            long locked = current.locked();
            if (deposit) {
                if (treasuryBalance < amount) throw new IllegalArgumentException("国庫の残高が不足しています。");
                if (deposited > Long.MAX_VALUE - amount) throw new IllegalArgumentException("準備金の上限を超えます。");
                deposited += amount;
                treasury.save(connection, id, actor, amount, Action.RES_DEP, treasuryBalance - amount);
            } else {
                if (deposited - locked < amount) throw new IllegalArgumentException("引き出し可能な準備金が不足しています。");
                if (treasuryBalance > Long.MAX_VALUE - amount) throw new IllegalArgumentException("国庫の上限を超えます。");
                deposited -= amount;
                treasury.save(connection, id, actor, amount, Action.RES_WD, treasuryBalance + amount);
            }
            write(connection, id, deposited, locked, current.exists());
            return new Exchange.Reserve(deposited, locked);
        });
    }

    /** Locks up to {@code gold} of unreserved collateral, or releases {@code min(locked, gold)}. Deposits never change. */
    public static void adjust(Connection connection, SqlDialect dialect, String org, long gold, boolean lock)
            throws SQLException {
        if (gold <= 0) throw new IllegalArgumentException("金額は正の整数で指定してください。");
        String id = TreasuryAccess.canonicalId(org);
        var current = read(connection, dialect, id);
        long locked = current.locked();
        if (lock) {
            if (current.deposited() - locked < gold) {
                throw new IllegalArgumentException("準備金の未拘束額が不足しています。");
            }
            locked += gold;
        } else {
            locked -= Math.min(locked, gold);
        }
        if (current.exists() && locked != current.locked()) write(connection, id, current.deposited(), locked, true);
    }

    private static Row read(Connection connection, SqlDialect dialect, String org) throws SQLException {
        try (var query = connection.prepareStatement(
                "SELECT deposited, locked FROM exchange_reserves WHERE org_id = ?" + dialect.forUpdate())) {
            query.setString(1, org);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) return new Row(false, 0, 0);
                long deposited = rows.getLong(1);
                long locked = rows.getLong(2);
                if (deposited < 0 || locked < 0 || locked > deposited) throw new SQLException("Invalid reserve row");
                return new Row(true, deposited, locked);
            }
        }
    }

    private static void write(Connection connection, String org, long deposited, long locked, boolean exists)
            throws SQLException {
        String sql = exists
                ? "UPDATE exchange_reserves SET deposited = ?, locked = ? WHERE org_id = ?"
                : "INSERT INTO exchange_reserves (org_id, deposited, locked) VALUES (?, ?, ?)";
        try (var update = connection.prepareStatement(sql)) {
            if (exists) {
                update.setLong(1, deposited);
                update.setLong(2, locked);
                update.setString(3, org);
            } else {
                update.setString(1, org);
                update.setLong(2, deposited);
                update.setLong(3, locked);
            }
            if (update.executeUpdate() != 1) throw new SQLException("Reserve update failed");
        }
    }

    private record Row(boolean exists, long deposited, long locked) {}
}
