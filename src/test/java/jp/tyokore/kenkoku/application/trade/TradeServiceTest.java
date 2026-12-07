package jp.tyokore.kenkoku.application.trade;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.storage.SqliteStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class TradeServiceTest {
    @TempDir Path directory;

    @Test void settlesCostAndRewardTogetherAndRejectsInsufficientUpfrontFunds() throws Exception {
        UUID player = UUID.randomUUID();
        try (var store = SqliteStore.open(directory)) {
            var balances = new BalanceRepository(store);
            var service = new TradeService(balances);
            balances.set(player, 100);
            assertTrue(service.settleCurrency(player, 80, 30));
            assertEquals(50, balances.get(player));
            assertFalse(service.settleCurrency(player, 60, 100));
            assertEquals(50, balances.get(player));
            assertFalse(service.settleCurrency(player, 0, Long.MAX_VALUE));
            assertEquals(50, balances.get(player));
            balances.set(player, Long.MAX_VALUE);
            assertTrue(service.settleCurrency(player, Long.MAX_VALUE, Long.MAX_VALUE));
            assertEquals(Long.MAX_VALUE, balances.get(player));
            UUID firstTrade = UUID.randomUUID();
            assertTrue(service.settleCurrency(firstTrade, 0, 20));
            assertEquals(20, balances.get(firstTrade));
            assertThrows(IllegalArgumentException.class, () -> service.settleCurrency(player, -1, 0));
            assertThrows(IllegalArgumentException.class, () -> service.settleCurrency(player, 0, -1));
        }
    }

    @Test void failedSaveDoesNotChargeOrReward() throws Exception {
        UUID player = UUID.randomUUID();
        try (var store = SqliteStore.open(directory)) {
            var balances = new BalanceRepository(store);
            balances.set(player, 100);
            var service = new TradeService(balances);
            store.execute(connection -> {
                try (var statement = connection.createStatement()) {
                    statement.executeUpdate("CREATE TRIGGER reject_trade BEFORE UPDATE ON balances BEGIN SELECT RAISE(ABORT, 'test failure'); END");
                }
                return null;
            });
            assertThrows(SQLException.class, () -> service.settleCurrency(player, 50, 10));
            assertEquals(100, balances.get(player));
            store.close();
            assertThrows(SQLException.class, () -> service.settleCurrency(player, 0, 10));
        }
    }

    @Test void competingConnectionsCannotPayUsingTheSameBalance() throws Exception {
        UUID player = UUID.randomUUID();
        try (var first = SqliteStore.open(directory); var second = SqliteStore.open(directory);
             var pool = Executors.newFixedThreadPool(2)) {
            var balances = new BalanceRepository(first);
            balances.set(player, 100);
            var one = new TradeService(balances);
            var two = new TradeService(new BalanceRepository(second));
            var start = new CountDownLatch(1);
            var a = pool.submit(() -> { start.await(); return one.settleCurrency(player, 80, 5); });
            var b = pool.submit(() -> { start.await(); return two.settleCurrency(player, 80, 5); });
            start.countDown();
            assertNotEquals(a.get(), b.get());
            assertEquals(25, balances.get(player));
        }
    }
}
