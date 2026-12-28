package jp.tyokore.kenkoku.infrastructure.treasury;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.storage.SqlDialect;
import jp.tyokore.kenkoku.infrastructure.treasury.Treasury.Action;

final class TreasuryAccess {
    private TreasuryAccess() {}

    static String canonicalId(String org) {
        if (org != null && org.length() == 36) {
            String id;
            try {
                id = UUID.fromString(org).toString();
            } catch (IllegalArgumentException invalid) {
                throw new IllegalArgumentException("組織UUIDが不正です。");
            }
            if (!id.equalsIgnoreCase(org)) throw new IllegalArgumentException("組織UUIDが不正です。");
            return id;
        }
        int country;
        try {
            country = Integer.parseInt(org);
            if (country <= 0) throw new NumberFormatException();
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException("国IDまたは独立組織のUUIDを指定してください。");
        }
        return Integer.toString(country);
    }

    // The caller owns the transaction. Lock the organization before the actor's membership.
    static String require(Connection connection, SqlDialect dialect, UUID actor, String org, Action action)
            throws SQLException {
        String lock = dialect.forUpdate();
        String id = canonicalId(org);
        if (id.length() == 36) {
            requireRow(connection, "SELECT 1 FROM independent_organizations WHERE org_id = ?" + lock, id);
            try (var stmt = connection.prepareStatement(
                    "SELECT is_host FROM independent_roster r WHERE org_id = ? AND player_uuid = ?"
                            + " AND NOT EXISTS (SELECT 1 FROM independent_retirements t WHERE t.org_id = r.org_id)" + lock)) {
                stmt.setString(1, id);
                stmt.setString(2, actor.toString());
                try (var rows = stmt.executeQuery()) {
                    if (!rows.next() || (action == Action.WITHDRAW && rows.getInt(1) != 1)) {
                        throw new IllegalArgumentException("この組織の国庫を操作する権限がありません。");
                    }
                }
            }
            return id;
        }
        int country = Integer.parseInt(id);
        requireRow(connection, "SELECT 1 FROM countries WHERE id = ? AND deleted = 0" + lock, country);
        requireRow(connection, "SELECT 1 FROM nationalities WHERE country_id = ? AND player_uuid = ?" + lock,
                country, actor.toString());
        if (action == Action.WITHDRAW) {
            requireRow(connection, "SELECT 1 FROM country_kings WHERE country_id = ? AND player_uuid = ?" + lock,
                    country, actor.toString());
        }
        return id;
    }

    private static void requireRow(Connection connection, String sql, Object... args) throws SQLException {
        try (var query = connection.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) query.setObject(i + 1, args[i]);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("対象が存在しないか、国庫の操作権限がありません。");
            }
        }
    }
}
