package jp.tyokore.kenkoku.infrastructure.territory;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import jp.tyokore.kenkoku.infrastructure.treasury.TreasuryRepository;

public final class GuestRepository {
    public record Invite(int country, UUID guest, UUID inviter, UUID token) {}
    private final JdbcStore store;

    public GuestRepository(JdbcStore store) {
        this.store = store;
    }

    private void check(Connection connection, Invite invite) throws SQLException {
        try (var sql = connection.prepareStatement("""
                SELECT 1 FROM countries c JOIN nationalities n ON c.id = n.country_id
                WHERE c.id = ? AND c.deleted = 0 AND n.player_uuid = ?
                """ + store.dialect().forUpdate())) {
            sql.setInt(1, invite.country());
            sql.setString(2, invite.inviter().toString());
            try (var rows = sql.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("招待者の国籍を確認できません。");
            }
        }
        try (var sql = connection.prepareStatement(
                "SELECT 1 FROM nationalities WHERE country_id = ? AND player_uuid = ?" + store.dialect().forUpdate())) {
            sql.setInt(1, invite.country());
            sql.setString(2, invite.guest().toString());
            try (var rows = sql.executeQuery()) {
                if (rows.next()) throw new IllegalArgumentException("自国民は招待できません。");
            }
        }
    }

    public Invite invite(int country, UUID guest, UUID inviter) throws SQLException {
        var invite = new Invite(country, guest, inviter, UUID.randomUUID());
        return store.transaction(connection -> {
            check(connection, invite);
            try (var sql = connection.prepareStatement(
                    "DELETE FROM territory_guests WHERE country_id = ? AND guest_uuid = ? AND expires_at BETWEEN 1 AND ?")) {
                sql.setInt(1, country);
                sql.setString(2, guest.toString());
                sql.setLong(3, System.currentTimeMillis());
                sql.executeUpdate();
            }
            try (var sql = connection.prepareStatement(store.dialect().insertIgnoringDuplicates(
                    "INSERT INTO territory_guests (country_id, guest_uuid, inviter_uuid, invitation_id, expires_at)"
                            + " VALUES (?, ?, ?, ?, 0)"))) {
                sql.setInt(1, country);
                sql.setString(2, guest.toString());
                sql.setString(3, inviter.toString());
                sql.setString(4, invite.token().toString());
                if (sql.executeUpdate() != 1) throw new IllegalArgumentException("招待中またはゲスト登録済みです。");
            }
            return invite;
        });
    }

    public boolean isPending(Invite invite) throws SQLException {
        return store.execute(connection -> {
            try (var sql = connection.prepareStatement("""
                    SELECT 1 FROM territory_guests WHERE country_id = ? AND guest_uuid = ?
                    AND invitation_id = ? AND expires_at = 0
                    """)) {
                sql.setInt(1, invite.country());
                sql.setString(2, invite.guest().toString());
                sql.setString(3, invite.token().toString());
                try (var rows = sql.executeQuery()) {
                    return rows.next();
                }
            }
        });
    }

    public void accept(Invite invite) throws SQLException {
        store.transaction(connection -> {
            check(connection, invite);
            try (var sql = connection.prepareStatement("""
                    UPDATE territory_guests SET expires_at = ? WHERE country_id = ? AND guest_uuid = ?
                    AND inviter_uuid = ? AND invitation_id = ? AND expires_at = 0
                    """)) {
                sql.setLong(1, System.currentTimeMillis() + 86_400_000L);
                sql.setInt(2, invite.country());
                sql.setString(3, invite.guest().toString());
                sql.setString(4, invite.inviter().toString());
                sql.setString(5, invite.token().toString());
                if (sql.executeUpdate() != 1) throw new IllegalArgumentException("無効な招待です。再招待が必要です。");
            }
            return null;
        });
    }

    public void revoke(int country, UUID guest, UUID actor) throws SQLException {
        store.transaction(connection -> {
            try (var sql = connection.prepareStatement(
                    "DELETE FROM territory_guests WHERE country_id = ? AND guest_uuid = ? AND inviter_uuid = ?")) {
                sql.setInt(1, country);
                sql.setString(2, guest.toString());
                sql.setString(3, actor.toString());
                if (sql.executeUpdate() == 1) return null;
            }
            new TreasuryRepository(store).requireKing(connection, actor, country);
            try (var sql = connection.prepareStatement(
                    "DELETE FROM territory_guests WHERE country_id = ? AND guest_uuid = ?")) {
                sql.setInt(1, country);
                sql.setString(2, guest.toString());
                if (sql.executeUpdate() == 0) throw new IllegalArgumentException("招待がありません。");
            }
            return null;
        });
    }

    public void cancel(Invite invite) throws SQLException {
        store.execute(connection -> {
            try (var sql = connection.prepareStatement(
                    "DELETE FROM territory_guests WHERE invitation_id = ? AND expires_at = 0")) {
                sql.setString(1, invite.token().toString());
                return sql.executeUpdate();
            }
        });
    }

    public static void cancelPending(Connection connection, UUID inviter) throws SQLException {
        try (var sql = connection.prepareStatement(
                "DELETE FROM territory_guests WHERE expires_at = 0 AND inviter_uuid = ?")) {
            sql.setString(1, inviter.toString());
            sql.executeUpdate();
        }
    }

    public void clearPending() throws SQLException {
        store.execute(connection -> {
            try (var sql = connection.createStatement()) {
                return sql.executeUpdate("DELETE FROM territory_guests WHERE expires_at = 0");
            }
        });
    }
}
