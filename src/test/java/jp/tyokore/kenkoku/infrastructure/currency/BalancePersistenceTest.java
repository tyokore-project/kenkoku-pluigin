package jp.tyokore.kenkoku.infrastructure.currency;

import jp.tyokore.kenkoku.application.currency.BalanceService;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import jp.tyokore.kenkoku.infrastructure.storage.SqliteStore;
import static org.junit.jupiter.api.Assertions.*;

class BalancePersistenceTest {
    @TempDir Path directory;

    @Test void committedOperationsSurviveReopenAndFailedWriteDoesNotChangeBalance() throws Exception {
        UUID player = UUID.randomUUID();
        try (var store = SqliteStore.open(directory)) {
            var balances = new BalanceRepository(store);
            var service = new BalanceService(balances);
            balances.initialize(player);
            assertTrue(service.deposit(player, 42));
            assertTrue(service.withdraw(player, 9));
            store.execute(connection -> {
                try (var statement = connection.createStatement()) {
                    statement.executeUpdate("""
                        CREATE TRIGGER reject_balance_update BEFORE UPDATE ON balances
                        BEGIN SELECT RAISE(ABORT, 'simulated storage failure'); END
                        """);
                }
                return null;
            });
            assertThrows(SQLException.class, () -> service.deposit(player, 7));
            assertThrows(SQLException.class, () -> service.withdraw(player, 1));
        }
        try (var store = SqliteStore.open(directory)) {
            var balances = new BalanceRepository(store);
            balances.initialize(player);
            assertEquals(33, balances.get(player));
        }
    }
}
