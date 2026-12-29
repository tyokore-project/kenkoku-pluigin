package jp.tyokore.kenkoku.infrastructure.currency;

import java.nio.file.Path;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteRecovery.Kind;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteRecovery.Pending;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class BanknoteRecoveryTest {
    @TempDir Path directory;

    private final UUID player = UUID.randomUUID();

    @Test void blocksASecondDepositUntilTheUnknownOutcomeIsResolved() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            var recovery = new BanknoteRecovery(store);

            // The deposit was saved but the note could not be consumed afterwards.
            balances.deposit(player, 100);
            assertTrue(recovery.begin(player, Kind.DEPOSIT, 100));

            // A retry is refused while pending, so the value is not deposited twice.
            if (recovery.begin(player, Kind.DEPOSIT, 100)) balances.deposit(player, 100);
            assertEquals(100, balances.get(player));

            recovery.complete(player);
            assertTrue(recovery.begin(player, Kind.DEPOSIT, 100));
            balances.deposit(player, 100);
            recovery.complete(player);
            assertEquals(200, balances.get(player));
        }
    }

    @Test void keepsUnknownWithdrawalsAcrossReopening() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var recovery = new BanknoteRecovery(store);
            // The balance was withdrawn but the banknote delivery failed: record it, never retry automatically.
            assertTrue(recovery.begin(player, Kind.WITHDRAWAL, 40));
            assertFalse(recovery.begin(player, Kind.WITHDRAWAL, 40));
        }
        try (var store = JdbcStore.open(directory)) {
            var recovery = new BanknoteRecovery(store);
            assertEquals(new Pending(player, Kind.WITHDRAWAL, 40), recovery.pending(player).orElseThrow());
            assertEquals(1, recovery.all().size());
            recovery.complete(player);
            assertTrue(recovery.pending(player).isEmpty());
        }
    }
}
