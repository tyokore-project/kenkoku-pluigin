package jp.tyokore.kenkoku.application.currency;

import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import jp.tyokore.kenkoku.infrastructure.storage.SqliteStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class BalanceServiceTest {
    @TempDir Path directory;

    @Test void rejectsInsufficientFundsOverflowAndNegativeAmounts() throws Exception {
        UUID player = UUID.randomUUID();
        try (var store = SqliteStore.open(directory)) {
            var repo = new BalanceRepository(store);
            var service = new BalanceService(repo);
            assertFalse(service.withdraw(player, 1));
            assertTrue(service.deposit(player, Long.MAX_VALUE));
            assertFalse(service.deposit(player, 1));
            assertEquals(Long.MAX_VALUE, repo.get(player));
            assertTrue(service.withdraw(player, Long.MAX_VALUE));
            assertEquals(0, repo.get(player));
            assertThrows(IllegalArgumentException.class, () -> service.deposit(player, -1));
            assertThrows(IllegalArgumentException.class, () -> service.withdraw(player, -1));
            store.close();
            assertThrows(SQLException.class, () -> service.deposit(player, 1));
        }
    }

    @Test void freeOperationsDoNotRequireAnExistingAccount() throws Exception {
        try (var store = SqliteStore.open(directory)) {
            var repo = new BalanceRepository(store);
            assertTrue(new BalanceService(repo).withdraw(UUID.randomUUID(), 0));
        }
    }

    @Test void competingConnectionsCannotSpendTheSameBalance() throws Exception {
        UUID player = UUID.randomUUID();
        try (var first = SqliteStore.open(directory); var second = SqliteStore.open(directory);
             var pool = Executors.newFixedThreadPool(2)) {
            var repo = new BalanceRepository(first);
            repo.set(player, 100);
            var one = new BalanceService(repo);
            var two = new BalanceService(new BalanceRepository(second));
            var start = new CountDownLatch(1);
            var a = pool.submit(() -> { start.await(); return one.withdraw(player, 80); });
            var b = pool.submit(() -> { start.await(); return two.withdraw(player, 80); });
            start.countDown();
            assertNotEquals(a.get(), b.get());
            assertEquals(20, repo.get(player));
        }
    }
}
