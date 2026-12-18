package jp.tyokore.kenkoku.application.currency;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.application.currency.WalletService.WithdrawResult;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteFactory;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteRecovery;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class WalletServiceTest {
    @TempDir Path directory;

    private final BanknoteFactory notes = mock(BanknoteFactory.class);
    private final ItemStack note = mock(ItemStack.class);
    private final Player player = mock(Player.class);
    private final Logger logger = mock(Logger.class);
    private final UUID id = UUID.randomUUID();

    @Test void withdrawsTheAmountAndGivesOneBanknote() throws Exception {
        when(player.getUniqueId()).thenReturn(id);
        when(notes.create(10)).thenReturn(note);
        when(note.clone()).thenReturn(note);
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            balances.deposit(id, 20);
            var wallet = new WalletService(balances, notes, new BanknoteRecovery(store), logger);

            assertEquals(WithdrawResult.WITHDRAWN, wallet.withdraw(player, 10));

            assertEquals(10, balances.get(id));
            verify(inventory).addItem(note);
        }
    }

    @Test void keepsTheBalanceWhenItIsInsufficient() throws Exception {
        when(player.getUniqueId()).thenReturn(id);
        when(notes.create(10)).thenReturn(note);
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            balances.deposit(id, 5);
            var wallet = new WalletService(balances, notes, new BanknoteRecovery(store), logger);

            assertEquals(WithdrawResult.INSUFFICIENT_BALANCE, wallet.withdraw(player, 10));

            assertEquals(5, balances.get(id));
            verify(player, never()).getInventory();
        }
    }

    @Test void reportsSaveFailures() throws Exception {
        when(player.getUniqueId()).thenReturn(id);
        when(notes.create(10)).thenReturn(note);
        var store = JdbcStore.open(directory);
        var wallet = new WalletService(new BalanceRepository(store), notes, new BanknoteRecovery(store), logger);
        store.close();

        assertEquals(WithdrawResult.SAVE_FAILED, wallet.withdraw(player, 10));
        verify(player, never()).getInventory();
    }

    @Test void refundsTheBalanceWhenBanknoteDeliveryFails() throws Exception {
        when(player.getUniqueId()).thenReturn(id);
        when(notes.create(10)).thenReturn(note);
        when(note.clone()).thenReturn(note);
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.addItem(any())).thenThrow(new IllegalStateException("inventory unavailable"));
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            balances.deposit(id, 10);
            var recovery = new BanknoteRecovery(store);
            var wallet = new WalletService(balances, notes, recovery, logger);

            assertEquals(WithdrawResult.DELIVERY_FAILED, wallet.withdraw(player, 10));

            assertEquals(10, balances.get(id));
            assertTrue(recovery.pending(id).isEmpty());
            verify(logger).log(eq(Level.SEVERE), contains("refunded"), any(Throwable.class));
        }
    }

    @Test void logsSevereAndKeepsPendingWhenWithdrawalSaveFails() throws Exception {
        when(player.getUniqueId()).thenReturn(id);
        when(notes.create(10)).thenReturn(note);
        var failure = new java.sql.SQLException("lost connection");
        var balances = mock(BalanceRepository.class);
        when(balances.withdraw(id, 10)).thenThrow(failure);
        try (var store = JdbcStore.open(directory)) {
            var recovery = new BanknoteRecovery(store);
            var wallet = new WalletService(balances, notes, recovery, logger);

            assertEquals(WithdrawResult.SAVE_FAILED, wallet.withdraw(player, 10));

            assertTrue(recovery.pending(id).isPresent());
            verify(logger).log(eq(Level.SEVERE), contains(id.toString()), same(failure));
            verify(logger).log(eq(Level.SEVERE), contains("10"), same(failure));
            verify(player, never()).getInventory();
        }
    }

    @Test void blocksAWithdrawalWhileAnOutcomeIsPending() throws Exception {
        when(player.getUniqueId()).thenReturn(id);
        when(notes.create(10)).thenReturn(note);
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            var recovery = new BanknoteRecovery(store);
            assertTrue(recovery.begin(id, BanknoteRecovery.Kind.WITHDRAWAL, 10));
            var wallet = new WalletService(balances, notes, recovery, logger);

            assertEquals(WithdrawResult.PENDING_RECOVERY, wallet.withdraw(player, 10));
            verify(player, never()).getInventory();
        }
    }

    @Test void dropsTheBanknoteWhenTheInventoryIsFull() throws Exception {
        when(player.getUniqueId()).thenReturn(id);
        when(notes.create(10)).thenReturn(note);
        when(note.clone()).thenReturn(note);
        PlayerInventory inventory = mock(PlayerInventory.class);
        var overflow = new HashMap<Integer, ItemStack>();
        overflow.put(0, note);
        when(inventory.addItem(any())).thenReturn(overflow);
        when(player.getInventory()).thenReturn(inventory);
        World world = mock(World.class);
        when(player.getWorld()).thenReturn(world);
        when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            balances.deposit(id, 10);

            assertEquals(WithdrawResult.WITHDRAWN,
                    new WalletService(balances, notes, new BanknoteRecovery(store), logger).withdraw(player, 10));

            verify(world).dropItemNaturally(any(Location.class), eq(note));
        }
    }
}
