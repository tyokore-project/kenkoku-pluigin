package jp.tyokore.kenkoku.infrastructure.treasury;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import jp.tyokore.kenkoku.infrastructure.treasury.Treasury.Action;

public final class CoinRegistry {
    private static final String COMMON_ID = "G";

    private record Stored(String id, String org, String name, String unit, long gold, long units,
            long proposedGold, long proposedUnits, String proposer, int deleted) {}

    private final JdbcStore store;

    public CoinRegistry(JdbcStore store, String commonName, String commonUnit) throws SQLException {
        this.store = Objects.requireNonNull(store);
        String name = requireName(commonName);
        String unit = requireUnit(commonUnit);
        store.execute(connection -> {
            createSchema(connection);
            return null;
        });
        store.transaction(connection -> {
            try (var insert = connection.prepareStatement(store.dialect().insertIgnoringDuplicates(
                    "INSERT INTO currencies (id, org_id, name, unit, gold, units, proposed_gold,"
                            + " proposed_units, proposer, deleted) VALUES ('G', NULL, ?, ?, 1, 1, 0, 0, NULL, 0)"))) {
                insert.setString(1, name);
                insert.setString(2, unit);
                insert.executeUpdate();
            }
            lockCurrencies(connection);
            requireUnique(connection, COMMON_ID, name);
            try (var update = connection.prepareStatement("UPDATE currencies SET name=?, unit=? WHERE id='G'")) {
                update.setString(1, name);
                update.setString(2, unit);
                update.executeUpdate();
            }
            return null;
        });
    }

    static void createSchema(Connection connection) throws SQLException {
        try (var sql = connection.createStatement()) {
            sql.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS currency_issuers (
                        org_id VARCHAR(36) PRIMARY KEY
                    )
                    """);
            sql.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS currencies (
                        id VARCHAR(36) PRIMARY KEY,
                        org_id VARCHAR(36),
                        name VARCHAR(128) NOT NULL,
                        unit VARCHAR(16) NOT NULL,
                        gold BIGINT NOT NULL,
                        units BIGINT NOT NULL,
                        proposed_gold BIGINT NOT NULL,
                        proposed_units BIGINT NOT NULL,
                        proposer VARCHAR(36),
                        deleted INTEGER NOT NULL,
                        FOREIGN KEY (org_id) REFERENCES currency_issuers(org_id)
                    )
                    """);
        }
    }

    public static void lockCurrencies(Connection connection) throws SQLException {
        try (var sql = connection.createStatement()) {
            sql.executeUpdate("UPDATE currencies SET gold=gold WHERE id='G'");
        }
    }

    public void create(UUID actor, String org, String name, String unit) throws SQLException {
        requireActor(actor);
        String validName = requireName(name);
        String validUnit = requireUnit(unit);
        store.transaction(connection -> {
            lockCurrencies(connection);
            String orgId = TreasuryAccess.require(connection, store.dialect(), actor, org, Action.WITHDRAW);
            requireUnique(connection, null, validName);
            try (var issuer = connection.prepareStatement(store.dialect().insertIgnoringDuplicates(
                    "INSERT INTO currency_issuers (org_id) VALUES (?)"))) {
                issuer.setString(1, orgId);
                issuer.executeUpdate();
            }
            try (var insert = connection.prepareStatement("""
                    INSERT INTO currencies (id, org_id, name, unit, gold, units, proposed_gold, proposed_units,
                            proposer, deleted)
                    VALUES (?, ?, ?, ?, 0, 0, 0, 0, NULL, 0)
                    """)) {
                insert.setString(1, UUID.randomUUID().toString());
                insert.setString(2, orgId);
                insert.setString(3, validName);
                insert.setString(4, validUnit);
                if (insert.executeUpdate() != 1) throw new SQLException("Currency creation failed");
            }
            return null;
        });
    }

    public void edit(UUID actor, Exchange.Coin coin, String name, String unit) throws SQLException {
        requireActor(actor);
        requireCoin(coin);
        String validName = requireName(name);
        String validUnit = requireUnit(unit);
        store.transaction(connection -> {
            Stored target = requireTarget(connection, actor, coin);
            requireUnique(connection, target.id(), validName);
            try (var update = connection.prepareStatement("""
                    UPDATE currencies SET name = ?, unit = ?, proposed_gold = 0, proposed_units = 0,
                            proposer = NULL
                    WHERE id = ?
                    """)) {
                update.setString(1, validName);
                update.setString(2, validUnit);
                update.setString(3, target.id());
                if (update.executeUpdate() != 1) throw new SQLException("Currency update failed");
            }
            return null;
        });
    }

    public void delete(UUID actor, Exchange.Coin coin) throws SQLException {
        requireActor(actor);
        requireCoin(coin);
        store.transaction(connection -> {
            Stored target = requireTarget(connection, actor, coin);
            try (var update = connection.prepareStatement("""
                    UPDATE currencies SET deleted = 1, proposed_gold = 0, proposed_units = 0, proposer = NULL
                    WHERE id = ?
                    """)) {
                update.setString(1, target.id());
                if (update.executeUpdate() != 1) throw new SQLException("Currency deletion failed");
            }
            return null;
        });
    }

    public void propose(UUID actor, Exchange.Coin coin, long gold, long units) throws SQLException {
        requireActor(actor);
        requireCoin(coin);
        if (gold <= 0 || units <= 0) {
            throw new IllegalArgumentException("交換レートは正の整数で指定してください。");
        }
        store.transaction(connection -> {
            Stored target = requireTarget(connection, actor, coin);
            try (var update = connection.prepareStatement("""
                    UPDATE currencies SET proposed_gold = ?, proposed_units = ?, proposer = ? WHERE id = ?
                    """)) {
                update.setLong(1, gold);
                update.setLong(2, units);
                update.setString(3, actor.toString());
                update.setString(4, target.id());
                if (update.executeUpdate() != 1) throw new SQLException("Currency proposal failed");
            }
            return null;
        });
    }

    public void approve(UUID operator, Exchange.Coin coin) throws SQLException {
        requireActor(operator);
        requireCoin(coin);
        String org = TreasuryAccess.canonicalId(coin.org());
        store.transaction(connection -> {
            lockCurrencies(connection);
            Stored target = load(connection, coin.id());
            requireSnapshot(coin, target, org);
            if (target.proposer() == null || target.proposedGold() <= 0 || target.proposedUnits() <= 0) {
                throw new IllegalArgumentException("承認できる提案がありません。");
            }
            UUID proposer;
            try {
                proposer = UUID.fromString(target.proposer());
            } catch (IllegalArgumentException invalid) {
                throw new IllegalArgumentException("提案者が不正です。");
            }
            if (proposer.equals(operator)) {
                throw new IllegalArgumentException("提案した本人は承認できません。");
            }
            TreasuryAccess.require(connection, store.dialect(), proposer, org, Action.WITHDRAW);
            try (var update = connection.prepareStatement("""
                    UPDATE currencies SET gold = ?, units = ?, proposed_gold = 0, proposed_units = 0,
                            proposer = NULL
                    WHERE id = ?
                    """)) {
                update.setLong(1, target.proposedGold());
                update.setLong(2, target.proposedUnits());
                update.setString(3, target.id());
                if (update.executeUpdate() != 1) throw new SQLException("Currency approval failed");
            }
            return null;
        });
    }

    // The caller owns the transaction.
    public static void retire(Connection connection, String org) throws SQLException {
        if (connection == null) throw new IllegalArgumentException("接続を指定してください。");
        String orgId = TreasuryAccess.canonicalId(org);
        try (var update = connection.prepareStatement("""
                UPDATE currencies SET deleted = 1, proposed_gold = 0, proposed_units = 0, proposer = NULL
                WHERE org_id = ?
                """)) {
            update.setString(1, orgId);
            update.executeUpdate();
        }
    }

    private Stored requireTarget(Connection connection, UUID actor, Exchange.Coin coin) throws SQLException {
        lockCurrencies(connection);
        String org = TreasuryAccess.require(connection, store.dialect(), actor, coin.org(), Action.WITHDRAW);
        Stored target = load(connection, coin.id());
        requireSnapshot(coin, target, org);
        return target;
    }

    private Stored load(Connection connection, String id) throws SQLException {
        try (var query = connection.prepareStatement("""
                SELECT id, org_id, name, unit, gold, units, proposed_gold, proposed_units, proposer, deleted
                FROM currencies WHERE id = ?
                """ + store.dialect().forUpdate())) {
            query.setString(1, id);
            try (var rows = query.executeQuery()) {
                if (!rows.next() || rows.getInt(10) != 0) {
                    throw new IllegalArgumentException("通貨が存在しません。");
                }
                return new Stored(rows.getString(1), rows.getString(2), rows.getString(3), rows.getString(4),
                        rows.getLong(5), rows.getLong(6), rows.getLong(7), rows.getLong(8),
                        rows.getString(9), rows.getInt(10));
            }
        }
    }

    private static void requireSnapshot(Exchange.Coin coin, Stored target, String org) {
        if (!target.id().equals(coin.id()) || !org.equals(target.org())
                || !Objects.equals(target.name(), coin.name()) || !Objects.equals(target.unit(), coin.unit())
                || target.gold() != coin.gold() || target.units() != coin.units()
                || target.proposedGold() != coin.proposedGold()
                || target.proposedUnits() != coin.proposedUnits()) {
            throw new IllegalArgumentException("通貨の内容が変更されています。再確認してください。");
        }
    }

    private static void requireUnique(Connection connection, String excludeId, String name)
            throws SQLException {
        try (var query = connection.createStatement();
                var rows = query.executeQuery("SELECT id, name FROM currencies")) {
            while (rows.next()) {
                if (excludeId != null && excludeId.equals(rows.getString(1))) continue;
                if (rows.getString(2).equalsIgnoreCase(name)) {
                    throw new IllegalArgumentException("同じ名前の通貨が既にあります。");
                }
            }
        }
    }

    private static Exchange.Coin requireCoin(Exchange.Coin coin) {
        if (coin == null || coin.id() == null || coin.id().isBlank()) {
            throw new IllegalArgumentException("通貨を指定してください。");
        }
        if (COMMON_ID.equals(coin.id()) || coin.org() == null) {
            throw new IllegalArgumentException("共通通貨は変更できません。");
        }
        return coin;
    }

    private static void requireActor(UUID actor) {
        if (actor == null) throw new IllegalArgumentException("プレイヤーを指定してください。");
    }

    private static String requireName(String name) {
        return requireText(name, 128, "通貨名は1〜128文字で、装飾や制御文字を含めず指定してください。");
    }

    private static String requireUnit(String unit) {
        return requireText(unit, 16, "通貨単位は1〜16文字で、装飾や制御文字を含めず指定してください。");
    }

    private static String requireText(String value, int maxLength, String message) {
        if (value == null) throw new IllegalArgumentException(message);
        String trimmed = value.strip();
        if (trimmed.isEmpty() || trimmed.length() > maxLength || trimmed.contains("§")
                || trimmed.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException(message);
        }
        return trimmed;
    }
}
