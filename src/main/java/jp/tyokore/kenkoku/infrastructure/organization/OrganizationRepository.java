package jp.tyokore.kenkoku.infrastructure.organization;

import jp.tyokore.kenkoku.infrastructure.treasury.TreasurySchema;
import jp.tyokore.kenkoku.infrastructure.treasury.CoinRegistry;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;

/** Independent organizations only. Country membership is derived from nationality. */
public final class OrganizationRepository {
    public record Membership(UUID id, String name, boolean host) {}
    public enum Change { ADD, REMOVE, PROMOTE, LEAVE, RESIGN }

    private final JdbcStore store;

    public OrganizationRepository(JdbcStore store) throws SQLException {
        this.store = store;
        store.execute(connection -> {
            TreasurySchema.create(connection);
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS independent_organizations (
                        org_id VARCHAR(36) PRIMARY KEY,
                        name VARCHAR(64) NOT NULL
                    )
                    """);
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS independent_retirements (
                        org_id VARCHAR(36) PRIMARY KEY REFERENCES independent_organizations(org_id)
                    )
                    """);
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS independent_roster (
                        org_id VARCHAR(36) NOT NULL REFERENCES independent_organizations(org_id),
                        player_uuid VARCHAR(36) NOT NULL,
                        is_host INTEGER NOT NULL CHECK(is_host IN (0, 1)),
                        PRIMARY KEY (org_id, player_uuid)
                    )
                    """);
            }
            return null;
        });
    }

    public UUID create(UUID actor, String name) throws SQLException {
        if (name.isBlank() || name.length() > 64 || name.contains("§") || name.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("組織名は装飾や制御文字を含めず1〜64文字で指定してください。");
        }
        UUID id = UUID.randomUUID();
        return store.transaction(connection -> {
            try (var insert = connection.prepareStatement(
                    "INSERT INTO independent_organizations (org_id, name) VALUES (?, ?)")) {
                insert.setString(1, id.toString());
                insert.setString(2, name);
                insert.executeUpdate();
            }
            join(connection, id, actor, true);
            return id;
        });
    }

    private static void join(Connection connection, UUID id, UUID player, boolean host) throws SQLException {
        try (var insert = connection.prepareStatement(
                "INSERT INTO independent_roster (org_id, player_uuid, is_host) VALUES (?, ?, ?)")) {
            insert.setString(1, id.toString());
            insert.setString(2, player.toString());
            insert.setInt(3, host ? 1 : 0);
            insert.executeUpdate();
        }
    }

    public List<Membership> memberships(UUID player) throws SQLException {
        return store.execute(connection -> {
            var result = new ArrayList<Membership>();
            try (var query = connection.prepareStatement("""
                    SELECT o.org_id, o.name, r.is_host FROM independent_organizations o
                    JOIN independent_roster r ON o.org_id = r.org_id
                    WHERE r.player_uuid = ? ORDER BY o.name, o.org_id
                    """)) {
                query.setString(1, player.toString());
                try (var rows = query.executeQuery()) {
                    while (rows.next()) result.add(new Membership(UUID.fromString(rows.getString(1)),
                            rows.getString(2), rows.getInt(3) == 1));
                }
            }
            return result;
        });
    }

    private String lockOrganization(Connection connection, UUID id) throws SQLException {
        try (var lock = connection.prepareStatement(
                "SELECT name FROM independent_organizations WHERE org_id = ?" + store.dialect().forUpdate())) {
            lock.setString(1, id.toString());
            try (var rows = lock.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("独立組織が見つかりません。");
                return rows.getString(1);
            }
        }
    }

    public String disband(UUID id, UUID actor, boolean confirmed) throws SQLException {
        return store.transaction(connection -> {
            CoinRegistry.lockCurrencies(connection);
            String name = lockOrganization(connection, id);
            try (var query = connection.prepareStatement(
                    "SELECT player_uuid, is_host FROM independent_roster WHERE org_id = ?")) {
                query.setString(1, id.toString());
                try (var rows = query.executeQuery()) {
                    if (!rows.next() || !actor.toString().equals(rows.getString(1)) || rows.getInt(2) != 1 || rows.next()) {
                        throw new IllegalArgumentException("解散できるのは所属者がホスト本人だけの場合です。");
                    }
                }
            }
            TreasurySchema.requireEmpty(connection, id.toString());
            if (!confirmed) return name;
            CoinRegistry.retire(connection, id.toString());
            try (var retire = connection.prepareStatement("INSERT INTO independent_retirements (org_id) VALUES (?)");
                    var leave = connection.prepareStatement("DELETE FROM independent_roster WHERE org_id = ? AND player_uuid = ?")) {
                retire.setString(1, id.toString());
                retire.executeUpdate();
                leave.setString(1, id.toString());
                leave.setString(2, actor.toString());
                if (leave.executeUpdate() != 1) throw new SQLException("Organization roster changed");
            }
            return name;
        });
    }

    public void change(UUID id, UUID actor, Change change, UUID target) throws SQLException {
        java.util.Objects.requireNonNull(change);
        store.transaction(connection -> {
            lockOrganization(connection, id);
            boolean authorized = false;
            boolean member = false;
            boolean host = false;
            int hosts = 0;
            try (var query = connection.prepareStatement(
                    "SELECT player_uuid, is_host FROM independent_roster WHERE org_id = ?"
                            + " AND (is_host = 1 OR player_uuid IN (?, ?))")) {
                query.setString(1, id.toString());
                query.setString(2, actor.toString());
                query.setString(3, target.toString());
                try (var rows = query.executeQuery()) {
                    while (rows.next()) {
                        UUID player = UUID.fromString(rows.getString(1));
                        boolean isHost = rows.getInt(2) == 1;
                        if (isHost) hosts++;
                        if (actor.equals(player)) authorized = change == Change.LEAVE ? actor.equals(target) : isHost;
                        if (target.equals(player)) {
                            member = true;
                            host = isHost;
                        }
                    }
                }
            }
            if (!authorized) throw new IllegalArgumentException("この操作を行う権限がありません。");
            if (change == Change.ADD) {
                if (member) throw new IllegalArgumentException("既に所属しています。");
                join(connection, id, target, false);
                return null;
            }
            if (!member) throw new IllegalArgumentException("対象者は所属していません。");
            if (change == Change.RESIGN && (!host || !actor.equals(target))) {
                throw new IllegalArgumentException("ホスト本人だけが辞任できます。");
            }
            if (host && change != Change.LEAVE && change != Change.RESIGN) throw new IllegalArgumentException("対象者はホストです。");
            if (host && hosts == 1) throw new IllegalArgumentException("最後のホストです。先に後任を任命してください。");
            String sql = switch (change) {
                case PROMOTE -> "UPDATE independent_roster SET is_host = 1 WHERE org_id = ? AND player_uuid = ?";
                case RESIGN -> "UPDATE independent_roster SET is_host = 0 WHERE org_id = ? AND player_uuid = ?";
                case LEAVE, REMOVE -> "DELETE FROM independent_roster WHERE org_id = ? AND player_uuid = ?";
                case ADD -> throw new IllegalStateException();
            };
            try (var update = connection.prepareStatement(sql)) {
                update.setString(1, id.toString());
                update.setString(2, target.toString());
                update.executeUpdate();
            }
            return null;
        });
    }
}
