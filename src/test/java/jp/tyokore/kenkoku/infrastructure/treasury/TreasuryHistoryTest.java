package jp.tyokore.kenkoku.infrastructure.treasury;

import java.sql.DriverManager;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TreasuryHistoryTest {
    @Test void recentFiltersByOrganizationAndCurrencyAndReturnsLatestTen() throws Exception {
        try (var connection = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            TreasurySchema.create(connection);
            var actor = UUID.randomUUID();
            try (var stmt = connection.prepareStatement("INSERT INTO treasury_history VALUES (?, ?, ?, ?, ?, ?, ?)")) {
                for (int i = 1; i <= 18; i++) {
                    stmt.setString(1, i > 16 ? "2" : "1");
                    stmt.setString(2, i == 16 ? "OTHER" : "G");
                    stmt.setString(3, actor.toString());
                    stmt.setLong(4, i * 1000);
                    stmt.setLong(5, i * 100);
                    stmt.setString(6, i % 2 == 0 ? "WITHDRAW" : "DEPOSIT");
                    stmt.setString(7, UUID.randomUUID().toString());
                    stmt.executeUpdate();
                }
            }
            long now = 20_000L;
            var result = TreasuryHistory.recent(connection, "1", now);
            assertEquals(10, result.size());
            assertEquals(2, TreasuryHistory.recent(connection, "2", now).size());
            assertTrue(TreasuryHistory.recent(connection, "3", now).isEmpty());
            assertEquals(actor, result.getFirst().actor());
            assertEquals(Treasury.Action.DEPOSIT, result.getFirst().action());
            assertEquals(Treasury.Action.WITHDRAW, result.getLast().action());
            assertEquals("1", result.get(0).org());
            assertEquals("G", result.get(0).currency());
            assertEquals(15000, result.get(0).timestamp());
            assertEquals(1500, result.get(0).amount());
            assertEquals("1", result.get(9).org());
            assertEquals("G", result.get(9).currency());
            assertEquals(6000, result.get(9).timestamp());
            assertEquals(600, result.get(9).amount());

            long boundary = java.time.Duration.ofDays(90).toMillis() + 17_000;
            assertEquals(2, TreasuryHistory.recent(connection, "2", boundary).size());
            assertEquals(1, TreasuryHistory.recent(connection, "2", boundary + 1).size());
            assertEquals(16, TreasuryHistory.purge(connection, boundary));
            assertEquals(1, TreasuryHistory.purge(connection, boundary + 1));
            assertEquals(18_000, TreasuryHistory.recent(connection, "2", boundary + 1).getFirst().timestamp());
        }
    }

    @Test void purgeAccessDeletesRowsOlderThan180Days() throws Exception {
        try (var connection = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            TreasurySchema.create(connection);
            long boundary = 1_700_000_000_000L;
            long now = boundary + java.time.Duration.ofDays(180).toMillis();
            try (var insert = connection.prepareStatement(
                    "INSERT INTO treasury_history_access VALUES (?, 'viewer', '1', ?, 0)")) {
                for (long time : new long[]{boundary - 1, boundary, boundary + 1}) {
                    insert.setString(1, UUID.randomUUID().toString());
                    insert.setLong(2, time);
                    insert.executeUpdate();
                }
            }
            assertEquals(1, TreasuryHistory.purgeAccess(connection, now));
            try (var query = connection.createStatement();
                    var rows = query.executeQuery("SELECT viewed_at FROM treasury_history_access ORDER BY viewed_at")) {
                assertTrue(rows.next());
                assertEquals(boundary, rows.getLong(1));
                assertTrue(rows.next());
                assertEquals(boundary + 1, rows.getLong(1));
                assertFalse(rows.next());
            }
        }
    }
}
