package jp.tyokore.kenkoku.application.currency;

import java.nio.file.Path;
import java.util.UUID;
import jp.tyokore.kenkoku.application.currency.BanknoteService.DepositResult;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteFactory;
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

    @Test void depositsOnlyOneNoteOfAStack() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            var service = new BanknoteService(balances);

            var use = service.use(player, note(100, 5), 1);

            assertEquals(new BanknoteService.Use(DepositResult.DEPOSITED, 100), use);
            assertEquals(100, balances.get(player));
        }
    }

    @Test void ignoresASecondEventInTheSameTick() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            var service = new BanknoteService(balances);
            ItemStack note = note(100, 1);

            assertEquals(DepositResult.DEPOSITED, service.use(player, note, 7).result());
            assertEquals(DepositResult.DUPLICATE, service.use(player, note, 7).result());
            assertEquals(DepositResult.DEPOSITED, service.use(player, note, 8).result());
            assertEquals(200, balances.get(player));
        }
    }

    @Test void reportsSaveFailures() throws Exception {
        var store = JdbcStore.open(directory);
        var service = new BanknoteService(new BalanceRepository(store));
        store.close();

        assertEquals(DepositResult.SAVE_FAILED, service.use(player, note(100, 1), 1).result());
    }

    @Test void reportsTheBalanceLimit() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            balances.set(player, Long.MAX_VALUE);
            var service = new BanknoteService(balances);

            assertEquals(DepositResult.LIMIT_REACHED, service.use(player, note(100, 1), 1).result());
            assertEquals(Long.MAX_VALUE, balances.get(player));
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
