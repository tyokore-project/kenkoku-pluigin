package jp.tyokore.kenkoku.infrastructure.treasury;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import static jp.tyokore.kenkoku.infrastructure.treasury.Treasury.Action;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class TreasuryHistory {
    private TreasuryHistory() {}

    private static final long RETENTION_MILLIS = java.time.Duration.ofDays(90).toMillis();
    private static final long ACCESS_RETENTION_MILLIS = java.time.Duration.ofDays(180).toMillis();

    static List<Treasury.Entry> recent(Connection connection, String org) throws SQLException {
        return recent(connection, org, System.currentTimeMillis());
    }

    static List<Treasury.Entry> recent(Connection connection, String org, long now) throws SQLException {
        long cutoff = now - RETENTION_MILLIS;
        List<Treasury.Entry> result = new ArrayList<>();
        String sql = "SELECT org_id, currency, actor_uuid, occurred_at, amount, direction "
                + "FROM treasury_history "
                + "WHERE org_id = ? AND currency = 'G' AND occurred_at >= ? "
                + "ORDER BY occurred_at DESC, event_id DESC "
                + "LIMIT 10";

        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, org);
            stmt.setLong(2, cutoff);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    String orgId = rs.getString("org_id");
                    String currency = rs.getString("currency");
                    UUID actor = UUID.fromString(rs.getString("actor_uuid"));
                    long timestamp = rs.getLong("occurred_at");
                    long amount = rs.getLong("amount");
                    String direction = rs.getString("direction");
                    Action action = switch (direction) {
                        case "DEPOSIT" -> Action.DEPOSIT;
                        case "CLAIM" -> Action.CLAIM;
                        case "WITHDRAW" -> Action.WITHDRAW;
                        case "FARE" -> Action.FARE;
                        case "RES_DEP" -> Action.RES_DEP;
                        case "RES_WD" -> Action.RES_WD;
                        default -> throw new SQLException("Unknown treasury direction");
                    };
                    result.add(new Treasury.Entry(orgId, currency, actor, timestamp, amount, action));
                }
            }
        }
        return result;
    }

    /** Physically deletes older rows across orgs where occurred_at is before the 90*24h cutoff from now. */
    static int purge(Connection connection, long now) throws SQLException {
        long cutoff = now - RETENTION_MILLIS;
        String sql = "DELETE FROM treasury_history WHERE occurred_at < ?";

        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setLong(1, cutoff);
            return stmt.executeUpdate();
        }
    }

    static int purgeAccess(Connection connection, long now) throws SQLException {
        try (var stmt = connection.prepareStatement("DELETE FROM treasury_history_access WHERE viewed_at < ?")) {
            stmt.setLong(1, now - ACCESS_RETENTION_MILLIS);
            return stmt.executeUpdate();
        }
    }
}
