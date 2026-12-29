package jp.tyokore.kenkoku.infrastructure.treasury;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;

public final class TreasuryRepository implements Treasury {
    private final JdbcStore store;

    public TreasuryRepository(JdbcStore store) {
        this.store = store;
    }

    @Override
    public long balance(UUID actor, String org) throws SQLException {
        return store.transaction(connection -> read(connection,
                TreasuryAccess.require(connection, store.dialect(), actor, org, Action.BALANCE)));
    }

    @Override
    public List<Entry> history(UUID actor, String org) throws SQLException {
        return store.transaction(connection -> TreasuryHistory.recent(connection,
                TreasuryAccess.require(connection, store.dialect(), actor, org, Action.HISTORY)));
    }

    public int purgeExpiredHistory(long now) throws SQLException {
        return store.transaction(connection -> TreasuryHistory.purge(connection, now)
                + TreasuryHistory.purgeAccess(connection, now));
    }

    @Override
    public List<Entry> investigate(UUID actor, String org) throws SQLException {
        String id = TreasuryAccess.canonicalId(org);
        return store.transaction(connection -> {
            var entries = TreasuryHistory.recent(connection, id);
            try (var audit = connection.prepareStatement("""
                    INSERT INTO treasury_history_access (access_id, viewer_uuid, org_id, viewed_at, entry_count)
                    VALUES (?, ?, ?, ?, ?)
                    """)) {
                audit.setString(1, UUID.randomUUID().toString());
                audit.setString(2, actor.toString());
                audit.setString(3, id);
                audit.setLong(4, System.currentTimeMillis());
                audit.setInt(5, entries.size());
                if (audit.executeUpdate() != 1) throw new SQLException("Treasury access audit failed");
            }
            return entries;
        });
    }

    private long read(Connection connection, String id) throws SQLException {
        try (var query = connection.prepareStatement(
                "SELECT amount FROM treasury_balances WHERE org_id = ? AND currency = 'G'" + store.dialect().forUpdate())) {
            query.setString(1, id);
            try (var rows = query.executeQuery()) {
                return rows.next() ? rows.getLong(1) : 0;
            }
        }
    }

    @Override
    public long transfer(UUID actor, String org, long amount, Action action) throws SQLException {
        boolean deposit = action == Action.DEPOSIT;
        if (!deposit && action != Action.WITHDRAW) throw new IllegalArgumentException("入出金を指定してください。");
        if (amount <= 0) throw new IllegalArgumentException("金額は正の整数で指定してください。");
        return store.transaction(connection -> {
            String id = TreasuryAccess.require(connection, store.dialect(), actor, org, action);
            long before = read(connection, id);
            if (deposit && before > Long.MAX_VALUE - amount) throw new IllegalArgumentException("国庫の上限を超えます。");
            if (!deposit && before < amount) throw new IllegalArgumentException("国庫の残高が不足しています。");
            if (!BalanceRepository.settleOn(connection, store.dialect(), actor, deposit ? amount : 0, deposit ? 0 : amount)) {
                throw new IllegalArgumentException(deposit ? "個人残高が不足しています。" : "個人残高の上限を超えます。");
            }
            long after = deposit ? before + amount : before - amount;
            save(connection, id, actor, amount, action, after);
            return after;
        });
    }

    public void requireKing(Connection connection, UUID actor, int country) throws SQLException {
        if (country <= 0) throw new IllegalArgumentException("国IDが不正です。");
        TreasuryAccess.require(connection, store.dialect(), actor, Integer.toString(country), Action.WITHDRAW);
    }

    public long payForPlot(Connection connection, UUID actor, int country, long price) throws SQLException {
        if (price <= 0) throw new IllegalArgumentException("取得費は正の整数で指定してください。");
        requireKing(connection, actor, country);
        String id = Integer.toString(country);
        long balance = read(connection, id);
        if (balance < price) throw new IllegalArgumentException("国庫の残高が不足しています。");
        save(connection, id, actor, price, Action.CLAIM, balance - price);
        return balance - price;
    }

    public void receiveFare(Connection connection, UUID payer, int country, long amount) throws SQLException {
        if (country <= 0) throw new IllegalArgumentException("国IDが不正です。");
        if (amount <= 0) throw new IllegalArgumentException("運賃は正の整数で指定してください。");
        try (var query = connection.prepareStatement(
                "SELECT 1 FROM countries WHERE id = ? AND deleted = 0" + store.dialect().forUpdate())) {
            query.setInt(1, country);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("対象の国が存在しません。");
            }
        }
        String id = Integer.toString(country);
        long before = read(connection, id);
        if (before > Long.MAX_VALUE - amount) throw new IllegalArgumentException("国庫の上限を超えます。");
        save(connection, id, payer, amount, Action.FARE, before + amount);
    }

    private void save(Connection connection, String id, UUID actor, long amount, Action action, long after)
            throws SQLException {
        try (var update = connection.prepareStatement(
                "INSERT INTO treasury_balances (org_id, currency, amount) VALUES (?, 'G', ?)"
                        + store.dialect().upsert("org_id, currency", "amount = excluded.amount"))) {
            update.setString(1, id);
            update.setLong(2, after);
            if (update.executeUpdate() < 1) throw new SQLException("Treasury update failed");
        }
        try (var insert = connection.prepareStatement("""
                INSERT INTO treasury_history (org_id, currency, actor_uuid, occurred_at, amount, direction, event_id)
                VALUES (?, 'G', ?, ?, ?, ?, ?)
                """)) {
            insert.setString(1, id);
            insert.setString(2, actor.toString());
            insert.setLong(3, System.currentTimeMillis());
            insert.setLong(4, amount);
            insert.setString(5, action.name());
            insert.setString(6, UUID.randomUUID().toString());
            if (insert.executeUpdate() != 1) throw new SQLException("Treasury history insertion failed");
        }
    }
}
