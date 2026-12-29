package jp.tyokore.kenkoku.infrastructure.treasury;

import java.sql.Connection;
import java.sql.SQLException;

public final class TreasurySchema {
    private TreasurySchema() {}

    public static void create(Connection connection) throws SQLException {
        CoinRegistry.createSchema(connection);
        ReserveRepository.create(connection);
        ExchangeRepository.createSchema(connection);
        WalletAccounts.create(connection);
        try (var sql = connection.createStatement()) {
            sql.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS treasury_balances (
                        org_id VARCHAR(36) NOT NULL,
                        currency VARCHAR(8) NOT NULL,
                        amount BIGINT NOT NULL,
                        PRIMARY KEY (org_id, currency)
                    )
                    """);
            sql.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS treasury_history_access (
                        access_id VARCHAR(36) PRIMARY KEY,
                        viewer_uuid VARCHAR(36) NOT NULL,
                        org_id VARCHAR(36) NOT NULL,
                        viewed_at BIGINT NOT NULL,
                        entry_count INTEGER NOT NULL
                    )
                    """);
            sql.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS treasury_history (
                        org_id VARCHAR(36) NOT NULL,
                        currency VARCHAR(8) NOT NULL,
                        actor_uuid VARCHAR(36) NOT NULL,
                        occurred_at BIGINT NOT NULL,
                        amount BIGINT NOT NULL CHECK (amount > 0),
                        direction VARCHAR(8) NOT NULL,
                        event_id VARCHAR(36) NOT NULL,
                        PRIMARY KEY (org_id, currency, occurred_at, event_id)
                    )
                    """);
        }
    }

    // The caller holds the organization's lock until deletion commits.
    public static void requireEmpty(Connection connection, String org) throws SQLException {
        try (var query = connection.prepareStatement(
                "SELECT 1 FROM exchange_reserves WHERE org_id = ? AND (deposited <> 0 OR locked <> 0)")) {
            query.setString(1, org);
            try (var rows = query.executeQuery()) {
                if (rows.next()) throw new IllegalArgumentException("準備金が残っています。");
            }
        }
        try (var query = connection.prepareStatement(
                "SELECT 1 FROM treasury_balances WHERE org_id = ? AND amount <> 0")) {
            query.setString(1, org);
            try (var rows = query.executeQuery()) {
                if (rows.next()) throw new IllegalArgumentException("国庫に資産または債務が残っています。");
            }
        }
    }
}
