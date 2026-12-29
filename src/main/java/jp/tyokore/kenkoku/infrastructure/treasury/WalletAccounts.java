package jp.tyokore.kenkoku.infrastructure.treasury;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import jp.tyokore.kenkoku.infrastructure.treasury.Exchange.Coin;
import jp.tyokore.kenkoku.infrastructure.treasury.Treasury.Action;

public final class WalletAccounts {
    public static final List<Long> AMOUNTS = List.of(1L, 10L, 100L, 1_000L, 10_000L, 100_000L, 1_000_000L);
    public record Selection(Coin coin, long amount) {}
    private final JdbcStore store;

    public WalletAccounts(JdbcStore store) {
        this.store = store;
    }

    static void create(Connection c) throws SQLException {
        try (var sql = c.createStatement()) {
            sql.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS wallet_preferences (
                        player_uuid VARCHAR(36) PRIMARY KEY, currency_id VARCHAR(36) NOT NULL,
                        amount BIGINT NOT NULL, FOREIGN KEY(currency_id) REFERENCES currencies(id))
                    """);
        }
    }

    public List<Coin> choices(UUID player) throws SQLException {
        return store.execute(c -> {
            var ids = new java.util.HashSet<String>();
            for (var query : List.of("SELECT country_id FROM nationalities WHERE player_uuid=?",
                    "SELECT org_id FROM independent_roster WHERE player_uuid=?")) {
                try (var sql = c.prepareStatement(query)) {
                    sql.setString(1, player.toString());
                    try (var rows = sql.executeQuery()) {
                        while (rows.next()) ids.add(rows.getString(1));
                    }
                }
            }
            return ExchangeRepository.coins(c, player).stream()
                    .filter(coin -> coin.org() == null || ids.contains(coin.org())).toList();
        });
    }

    public Selection selected(UUID player) throws SQLException {
        return store.execute(c -> {
            String id = "G";
            long amount = 1;
            try (var query = c.prepareStatement("SELECT currency_id,amount FROM wallet_preferences WHERE player_uuid=?")) {
                query.setString(1, player.toString());
                try (var row = query.executeQuery()) {
                    if (row.next()) {
                        id = row.getString(1);
                        amount = row.getLong(2);
                    }
                }
            }
            if (!AMOUNTS.contains(amount)) throw new IllegalArgumentException("引き出し額を再設定してください。");
            var coin = lookup(c, player, id);
            if (coin.org() != null) TreasuryAccess.require(c, store.dialect(), player, coin.org(), Action.BALANCE);
            return new Selection(coin, amount);
        });
    }

    private static Coin lookup(Connection c, UUID player, String id) throws SQLException {
        return ExchangeRepository.coins(c, player, id).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("この通貨は現在利用できません。"));
    }

    public Coin coin(UUID player, String id) throws SQLException {
        return store.execute(c -> lookup(c, player, id));
    }

    public void select(UUID player, String id, long amount) throws SQLException {
        if (!AMOUNTS.contains(amount)) throw new IllegalArgumentException("引き出し額が不正です。");
        store.transaction(c -> {
            CoinRegistry.lockCurrencies(c);
            var coin = lookup(c, player, id);
            if (coin.org() != null) TreasuryAccess.require(c, store.dialect(), player, coin.org(), Action.BALANCE);
            try (var sql = c.prepareStatement("INSERT INTO wallet_preferences(player_uuid,currency_id,amount) VALUES (?,?,?)"
                    + store.dialect().upsert("player_uuid", "currency_id=excluded.currency_id,amount=excluded.amount"))) {
                sql.setString(1, player.toString());
                sql.setString(2, id);
                sql.setLong(3, amount);
                sql.executeUpdate();
            }
            return null;
        });
    }

    // Depositing a note is independent of wallet preferences and membership.
    public boolean adjust(UUID player, String id, long delta) throws SQLException {
        if (id.equals("G") || delta == 0 || delta == Long.MIN_VALUE) throw new IllegalArgumentException();
        return store.transaction(c -> {
            CoinRegistry.lockCurrencies(c);
            Coin coin;
            try {
                coin = lookup(c, player, id);
                if (delta < 0) TreasuryAccess.require(c, store.dialect(), player, coin.org(), Action.BALANCE);
            } catch (IllegalArgumentException unavailable) {
                return false;
            }
            if (delta < 0 ? coin.balance() < -delta : coin.balance() > Long.MAX_VALUE - delta) return false;
            ExchangeRepository.change(store, c, player, coin, delta);
            return true;
        });
    }
}
