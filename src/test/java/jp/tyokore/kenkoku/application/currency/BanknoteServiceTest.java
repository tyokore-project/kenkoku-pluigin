package jp.tyokore.kenkoku.application.currency;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.UUID;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.application.currency.BanknoteService.DepositResult;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteFactory;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteRecovery;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BanknoteServiceTest {
    @TempDir Path directory;

    private final UUID player = UUID.randomUUID();
    private final Logger logger = mock(Logger.class);

    @Test void depositsOnlyOneNoteOfAStack() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            var service = new BanknoteService(balances, new BanknoteRecovery(store), logger);

            var amounts = new java.util.ArrayList<Integer>();
            var use = service.use(player, note(100, 5), 1, remaining -> {
                amounts.add(remaining);
                assertDoesNotThrow(() -> { assertEquals(0, balances.get(player)); });
            });

            assertEquals(java.util.List.of(4), amounts);
            assertEquals(new BanknoteService.Use(DepositResult.DEPOSITED, 100, 100), use);
            assertEquals(100, balances.get(player));
        }
    }

    @Test void ignoresASecondEventInTheSameTick() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            var service = new BanknoteService(balances, new BanknoteRecovery(store), logger);
            ItemStack note = note(100, 1);

            assertEquals(DepositResult.DEPOSITED, service.use(player, note, 7, ignored -> {}).result());
            assertEquals(DepositResult.DUPLICATE, service.use(player, note, 7, ignored -> {}).result());
            service.confirm(player);
            assertEquals(DepositResult.DEPOSITED, service.use(player, note, 8, ignored -> {}).result());
            assertEquals(200, balances.get(player));
        }
    }

    @Test void blocksARetryUntilTheDepositIsConfirmed() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            var service = new BanknoteService(balances, new BanknoteRecovery(store), logger);
            ItemStack note = note(100, 1);

            assertEquals(DepositResult.DEPOSITED, service.use(player, note, 1, ignored -> {}).result());
            assertEquals(DepositResult.PENDING_RECOVERY, service.use(player, note, 2, ignored -> {}).result());
            assertEquals(100, balances.get(player));
            service.confirm(player);
            assertEquals(DepositResult.DEPOSITED, service.use(player, note, 3, ignored -> {}).result());
            assertEquals(200, balances.get(player));
        }
    }

    @Test void keepsThePendingGuardWhenTheDepositSaveFails() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var balances = mock(BalanceRepository.class);
            when(balances.deposit(player, 100)).thenThrow(new SQLException("lost connection"));
            var recovery = new BanknoteRecovery(store);
            var service = new BanknoteService(balances, recovery, logger);
            ItemStack note = note(100, 1);

            assertEquals(DepositResult.SAVE_FAILED, service.use(player, note, 1, ignored -> {}).result());
            assertTrue(recovery.pending(player).isPresent());
            assertEquals(DepositResult.PENDING_RECOVERY, service.use(player, note, 2, ignored -> {}).result());
        }
    }

    @Test void keepsTheDepositWhenTheBalanceCannotBeRead() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var balances = mock(BalanceRepository.class);
            when(balances.deposit(player, 100)).thenReturn(true);
            when(balances.get(player)).thenThrow(new SQLException("lost connection"));
            var service = new BanknoteService(balances, new BanknoteRecovery(store), logger);

            var use = service.use(player, note(100, 1), 1, ignored -> {});

            assertEquals(DepositResult.DEPOSITED, use.result());
            assertEquals(100, use.value());
            assertEquals(-1, use.balance());
            verify(logger).log(eq(java.util.logging.Level.WARNING), anyString(), any(SQLException.class));
        }
    }

    @Test void failedInventorySaveNeverCreditsAndKeepsPending() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            var recovery = new BanknoteRecovery(store);
            var service = new BanknoteService(balances, recovery, logger);
            var result = service.use(player, note(100, 1), 1, remaining -> {
                assertEquals(0, remaining);
                throw new IllegalStateException("save failed");
            });
            assertEquals(DepositResult.SAVE_FAILED, result.result());
            assertEquals(0, balances.get(player));
            assertTrue(recovery.pending(player).isPresent());
            service.forget(player);
            assertEquals(DepositResult.PENDING_RECOVERY,
                    service.use(player, note(100, 1), 1, ignored -> fail()).result());
        }
    }

    @Test void reportsSaveFailures() throws Exception {
        var store = JdbcStore.open(directory);
        var service = new BanknoteService(new BalanceRepository(store), new BanknoteRecovery(store), logger);
        store.close();

        assertEquals(DepositResult.SAVE_FAILED, service.use(player, note(100, 1), 1, ignored -> {}).result());
    }

    @Test void reportsTheBalanceLimit() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            balances.set(player, Long.MAX_VALUE);
            var recovery = new BanknoteRecovery(store);
            var service = new BanknoteService(balances, recovery, logger);

            var amounts = new java.util.ArrayList<Integer>();
            assertEquals(DepositResult.LIMIT_REACHED, service.use(player, note(100, 1), 1, amounts::add).result());
            assertEquals(java.util.List.of(0, 1), amounts);
            assertEquals(Long.MAX_VALUE, balances.get(player));
            assertTrue(recovery.pending(player).isEmpty());
        }
    }

    private static ItemStack note(long value, int amount) {
        ItemStack note = mock(ItemStack.class);
        when(note.getAmount()).thenReturn(amount);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(note.hasItemMeta()).thenReturn(true);
        when(note.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        when(data.get(BanknoteFactory.VALUE_KEY, PersistentDataType.LONG)).thenReturn(value);
        return note;
    }
}
