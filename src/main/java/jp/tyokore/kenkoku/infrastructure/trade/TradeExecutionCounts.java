package jp.tyokore.kenkoku.infrastructure.trade;

import java.sql.SQLException;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;

public final class TradeExecutionCounts {
    private final JdbcStore store;

    public TradeExecutionCounts(JdbcStore store) throws SQLException {
        this.store = store;
        store.execute(connection -> {
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS trade_execution_counts (
                        trade_id INTEGER PRIMARY KEY CHECK(trade_id > 0),
                        count BIGINT NOT NULL CHECK(count > 0)
                    )
                    """);
            }
            return null;
        });
    }

    public void increment(int tradeId) throws SQLException {
        store.transaction(connection -> {
            try (var statement = connection.prepareStatement(
                    "INSERT INTO trade_execution_counts (trade_id, count) VALUES (?, 1)"
                            + store.dialect().upsert("trade_id", "count = trade_execution_counts.count + 1"))) {
                statement.setInt(1, tradeId);
                statement.executeUpdate();
            }
            return null;
        });
    }
}
