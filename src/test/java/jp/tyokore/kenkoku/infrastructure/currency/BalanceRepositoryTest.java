package jp.tyokore.kenkoku.infrastructure.currency;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.storage.SqliteStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class BalanceRepositoryTest {
    @TempDir Path directory;

    @Test void defaultsToZeroAndRetainsExistingBalanceOnInitialization() throws Exception {
        UUID player = UUID.randomUUID();
        try (var store = SqliteStore.open(directory)) {
            var balances = new BalanceRepository(store);
            assertEquals(0, balances.get(player));
            balances.initialize(player);
            balances.set(player, 25);
            balances.initialize(player);
            assertEquals(25, balances.get(player));
            assertEquals(0, balances.get(UUID.randomUUID()));
            assertThrows(IllegalArgumentException.class, () -> balances.set(player, -1));
        }
        try (var store = SqliteStore.open(directory)) {
            assertEquals(25, new BalanceRepository(store).get(player));
        }
    }

    @Test void closedStorageCannotReportSuccessfulSave() throws Exception {
        var store = SqliteStore.open(directory);
        var balances = new BalanceRepository(store);
        store.close();
        assertThrows(SQLException.class, () -> balances.set(UUID.randomUUID(), 1));
    }

    @Test void distinguishesUncertainSettlementFromConfirmedRollback() throws Exception {
        var store = org.mockito.Mockito.mock(SqliteStore.class);
        var unknown = org.mockito.Mockito.mock(SqliteStore.UncertainTransactionException.class);
        org.mockito.Mockito.doThrow(unknown).when(store).transaction(org.mockito.Mockito.any());
        var balances = new BalanceRepository(store);
        var failure = assertThrows(BalanceRepository.SettlementUncertainException.class,
                () -> balances.settle(UUID.randomUUID(), 1, 0));
        assertSame(unknown, failure.getCause());
    }
}
