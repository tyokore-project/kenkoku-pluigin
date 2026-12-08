package jp.tyokore.kenkoku.infrastructure.currency;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository.QuestSettlement;
import jp.tyokore.kenkoku.infrastructure.storage.SqliteStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class QuestCountRepositoryTest {
    @TempDir Path directory;

    @Test void countsAreScopedToPlayerAndTradeAndSurviveReopening() throws Exception {
        UUID player = UUID.randomUUID();
        try (var store = SqliteStore.open(directory)) {
            var balances = new BalanceRepository(store);
            assertEquals(QuestSettlement.SETTLED, balances.settleQuest(player, 7, 2, 0, 10));
            assertEquals(QuestSettlement.BALANCE_REJECTED, balances.settleQuest(player, 7, 2, 11, 50));
            assertEquals(1, balances.questCount(player, 7));
            assertEquals(0, balances.questCount(player, 8));
            assertEquals(0, balances.questCount(UUID.randomUUID(), 7));
        }
        try (var store = SqliteStore.open(directory)) {
            var balances = new BalanceRepository(store);
            assertEquals(1, balances.questCount(player, 7));
            assertEquals(10, balances.get(player));
        }
    }

    @Test void competingConnectionsShareTheLastCompletionAndNeverDoubleCredit() throws Exception {
        UUID player = UUID.randomUUID();
        try (var first = SqliteStore.open(directory); var second = SqliteStore.open(directory);
                var pool = Executors.newFixedThreadPool(2)) {
            var one = new BalanceRepository(first);
            var two = new BalanceRepository(second);
            var start = new CountDownLatch(1);
            var left = pool.submit(() -> { start.await(); return one.settleQuest(player, 7, 1, 0, 10); });
            var right = pool.submit(() -> { start.await(); return two.settleQuest(player, 7, 1, 0, 10); });
            start.countDown();
            var results = List.of(left.get(), right.get());
            assertTrue(results.contains(QuestSettlement.SETTLED));
            assertTrue(results.contains(QuestSettlement.LIMIT_REACHED));
            assertEquals(1, one.questCount(player, 7));
            assertEquals(10, two.get(player));
        }
    }

    @Test void failureSavingTheCountRollsBackCurrencyToo() throws Exception {
        UUID player = UUID.randomUUID();
        try (var store = SqliteStore.open(directory)) {
            var balances = new BalanceRepository(store);
            balances.set(player, 10);
            store.execute(connection -> {
                try (var statement = connection.createStatement()) {
                    statement.executeUpdate("CREATE TRIGGER reject_count BEFORE INSERT ON quest_counts BEGIN SELECT RAISE(ABORT, 'test failure'); END");
                }
                return null;
            });
            assertThrows(java.sql.SQLException.class, () -> balances.settleQuest(player, 7, 1, 10, 50));
            assertEquals(0, balances.questCount(player, 7));
            assertEquals(10, balances.get(player));
        }
    }
}
