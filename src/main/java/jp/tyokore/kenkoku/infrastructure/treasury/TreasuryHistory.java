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

    /** Returns the latest 10 treasury history entries for the given org. */
    static List<Treasury.Entry> recent(Connection connection, String org) throws SQLException {
        List<Treasury.Entry> result = new ArrayList<>();
        String sql = "SELECT org_id, currency, actor_uuid, occurred_at, amount, direction "
                + "FROM treasury_history "
                + "WHERE org_id = ? AND currency = 'G' "
                + "ORDER BY occurred_at DESC, event_id DESC "
                + "LIMIT 10";

        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, org);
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
                        case "WITHDRAW" -> Action.WITHDRAW;
                        default -> throw new SQLException("Unknown treasury direction");
                    };
                    result.add(new Treasury.Entry(orgId, currency, actor, timestamp, amount, action));
                }
            }
        }
        return result;
    }
}
