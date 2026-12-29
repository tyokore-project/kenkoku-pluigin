package jp.tyokore.kenkoku.infrastructure.treasury;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.domain.currency.ExchangeRate;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;

public final class ExchangeRepository implements Exchange {
    private final JdbcStore store;
    private final CoinRegistry registry;
    private final ReserveRepository reserves;

    public ExchangeRepository(JdbcStore store, String commonName, String commonUnit) throws SQLException {
        this.store = store;
        registry = new CoinRegistry(store, commonName, commonUnit);
        reserves = new ReserveRepository(store);
    }

    static void createSchema(Connection connection) throws SQLException {
        try (var sql = connection.createStatement()) {
            sql.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS currency_balances (
                        player_uuid VARCHAR(36) NOT NULL, currency_id VARCHAR(36) NOT NULL,
                        amount BIGINT NOT NULL CHECK(amount >= 0),
                        PRIMARY KEY(player_uuid, currency_id),
                        FOREIGN KEY(currency_id) REFERENCES currencies(id))
                    """);
            sql.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS exchange_history (
                        event_id VARCHAR(36) PRIMARY KEY, player_uuid VARCHAR(36) NOT NULL,
                        occurred_at BIGINT NOT NULL, source_id VARCHAR(36) NOT NULL,
                        target_id VARCHAR(36) NOT NULL, paid BIGINT NOT NULL,
                        gold BIGINT NOT NULL, received BIGINT NOT NULL)
                    """);
        }
    }

    @Override
    public List<Coin> list(UUID actor) throws SQLException {
        return store.execute(c -> coins(c, actor));
    }

    // Existing G balances stay authoritative for all legacy payment paths.
    static List<Coin> coins(Connection c, UUID actor) throws SQLException {
        return coins(c, actor, null);
    }

    static List<Coin> coins(Connection c, UUID actor, String id) throws SQLException {
        var result = new ArrayList<Coin>();
        try (var sql = c.prepareStatement("""
                SELECT c.id,c.org_id,c.name,c.unit,c.gold,c.units,c.proposed_gold,c.proposed_units,
                       COALESCE(CASE WHEN c.org_id IS NULL THEN b.amount ELSE a.amount END,0)
                FROM currencies c
                LEFT JOIN currency_balances a ON a.currency_id=c.id AND a.player_uuid=?
                LEFT JOIN balances b ON b.player_uuid=?
                WHERE c.deleted=0
                """ + (id == null ? " ORDER BY c.name,c.id" : " AND c.id=?"))) {
            sql.setString(1, actor.toString());
            sql.setString(2, actor.toString());
            if (id != null) sql.setString(3, id);
            try (var rows = sql.executeQuery()) {
                while (rows.next()) result.add(new Coin(rows.getString(1), rows.getString(2), rows.getString(3),
                        rows.getString(4), rows.getLong(5), rows.getLong(6), rows.getLong(7), rows.getLong(8), rows.getLong(9)));
            }
        }
        return List.copyOf(result);
    }

    @Override
    public List<Coin> approvable(UUID operator) throws SQLException {
        return store.execute(c -> {
            var ids = new java.util.HashSet<String>();
            try (var query = c.prepareStatement("SELECT id FROM currencies WHERE deleted=0 AND proposer<>?")) {
                query.setString(1, operator.toString());
                try (var rows = query.executeQuery()) {
                    while (rows.next()) ids.add(rows.getString(1));
                }
            }
            return coins(c, operator).stream().filter(coin -> ids.contains(coin.id())).toList();
        });
    }

    @Override
    public Quote quote(Coin from, Coin to, long amount) {
        if (from.id().equals(to.id())) throw new IllegalArgumentException("異なる通貨を指定してください。");
        if (from.gold() <= 0 || from.units() <= 0 || to.gold() <= 0 || to.units() <= 0)
            throw new IllegalArgumentException("承認された交換レートがありません。");
        long gold = new ExchangeRate(from.gold(), from.units()).toGold(amount);
        long received = new ExchangeRate(to.gold(), to.units()).fromGold(gold);
        if (amount > from.balance()) throw new IllegalArgumentException("残高が不足しています。");
        if (received > Long.MAX_VALUE - to.balance()) throw new IllegalArgumentException("受取残高の上限を超えます。");
        return new Quote(from, to, amount, gold, received);
    }

    @Override
    public void exchange(UUID actor, Quote request) throws SQLException {
        store.transaction(c -> {
            // Serialize with rate approval and retirement before taking a balance snapshot.
            CoinRegistry.lockCurrencies(c);
            var current = coins(c, actor);
            var from = request.from();
            var to = request.to();
            if (!current.contains(from) || !current.contains(to) || !request.equals(quote(from, to, request.amount())))
                throw new IllegalArgumentException("通貨・レート・残高が変わりました。再度見積もってください。");
            if (from.org() != null) ReserveRepository.adjust(c, store.dialect(), from.org(), request.gold(), true);
            if (to.org() != null) ReserveRepository.adjust(c, store.dialect(), to.org(), request.gold(), false);
            change(store, c, actor, from, -request.amount());
            change(store, c, actor, to, request.received());
            try (var sql = c.prepareStatement("""
                    INSERT INTO exchange_history(event_id,player_uuid,occurred_at,source_id,target_id,paid,gold,received)
                    VALUES (?,?,?,?,?,?,?,?)
                    """)) {
                sql.setString(1, UUID.randomUUID().toString());
                sql.setString(2, actor.toString());
                sql.setLong(3, System.currentTimeMillis());
                sql.setString(4, from.id());
                sql.setString(5, to.id());
                sql.setLong(6, request.amount());
                sql.setLong(7, request.gold());
                sql.setLong(8, request.received());
                if (sql.executeUpdate() != 1) throw new SQLException("Exchange history insertion failed");
            }
            return null;
        });
    }

    static void change(JdbcStore store, Connection c, UUID actor, Coin coin, long delta) throws SQLException {
        if (coin.org() == null) {
            if (!BalanceRepository.settleOn(c, store.dialect(), actor, Math.max(0, -delta), Math.max(0, delta)))
                throw new IllegalArgumentException("共通通貨の残高が不足しているか上限を超えます。");
            return;
        }
        try (var sql = c.prepareStatement("INSERT INTO currency_balances(player_uuid,currency_id,amount) VALUES (?,?,?)"
                + store.dialect().upsert("player_uuid, currency_id", "amount = excluded.amount"))) {
            sql.setString(1, actor.toString());
            sql.setString(2, coin.id());
            sql.setLong(3, Math.addExact(coin.balance(), delta));
            if (sql.executeUpdate() < 1) throw new SQLException("Currency balance update failed");
        }
    }

    @Override
    public void create(UUID actor, String org, String name, String unit) throws SQLException {
        registry.create(actor, org, name, unit);
    }

    @Override
    public void edit(UUID actor, Coin coin, String name, String unit) throws SQLException {
        registry.edit(actor, coin, name, unit);
    }

    @Override
    public void delete(UUID actor, Coin coin) throws SQLException {
        registry.delete(actor, coin);
    }

    @Override
    public void propose(UUID actor, Coin coin, long gold, long units) throws SQLException {
        registry.propose(actor, coin, gold, units);
    }

    @Override
    public void approve(UUID operator, Coin coin) throws SQLException {
        registry.approve(operator, coin);
    }

    @Override
    public Reserve reserve(UUID actor, String org) throws SQLException {
        return reserves.reserve(actor, org);
    }

    @Override
    public Reserve transfer(UUID actor, String org, long amount, boolean deposit) throws SQLException {
        return reserves.transfer(actor, org, amount, deposit);
    }
}
