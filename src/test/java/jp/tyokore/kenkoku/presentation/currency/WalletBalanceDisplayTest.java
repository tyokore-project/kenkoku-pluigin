package jp.tyokore.kenkoku.presentation.currency;

import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WalletBalanceDisplayTest {
    @Test void showsWhileEitherHandHoldsAWallet() {
        ItemStack wallet = wallet();
        ItemStack plain = mock(ItemStack.class);

        assertTrue(WalletBalanceDisplay.holdsWallet(true, wallet, plain));
        assertTrue(WalletBalanceDisplay.holdsWallet(true, plain, wallet));
        assertTrue(WalletBalanceDisplay.holdsWallet(true, wallet, wallet));
        assertFalse(WalletBalanceDisplay.holdsWallet(true, plain, plain));
    }

    @Test void stopsAfterSwitchingAwayLeavingOrLosingTheWallet() {
        ItemStack wallet = wallet();
        ItemStack plain = mock(ItemStack.class);
        ItemStack empty = mock(ItemStack.class);
        assertTrue(WalletBalanceDisplay.holdsWallet(true, wallet, empty));

        assertFalse(WalletBalanceDisplay.holdsWallet(true, plain, plain));

        assertTrue(WalletBalanceDisplay.holdsWallet(true, wallet, empty));
        assertFalse(WalletBalanceDisplay.holdsWallet(false, wallet, empty));
    }

    @Test void readsBalanceOnlyWhenDisplayingIt() throws Exception {
        var display = new WalletBalanceDisplay();
        var balances = mock(jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository.class);
        var currency = new jp.tyokore.kenkoku.infrastructure.currency.CurrencySettings("通貨", "G");
        var player = mock(org.bukkit.entity.Player.class);
        var inventory = mock(org.bukkit.inventory.PlayerInventory.class);
        var id = java.util.UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id);
        when(player.isOnline()).thenReturn(true);
        when(player.getInventory()).thenReturn(inventory);
        display.tick(player, balances, currency, 10);
        var wallet = wallet();
        when(inventory.getItemInMainHand()).thenReturn(wallet);
        when(player.isSneaking()).thenReturn(true);
        display.tick(player, balances, currency, 10);
        verifyNoInteractions(balances);
        when(player.isSneaking()).thenReturn(false);
        display.tick(player, balances, currency, 10);
        verify(balances).get(id);
    }

    @Test void prefersTheWithdrawAmountWhileSneaking() {
        assertEquals("100 G", WalletBalanceDisplay.text(false, "100 G", 1_000));
        assertEquals("引き出し額: 1000", WalletBalanceDisplay.text(true, "100 G", 1_000));
    }

    private static ItemStack wallet() {
        ItemStack item = mock(ItemStack.class);
        when(item.getType()).thenReturn(Material.LEATHER_HORSE_ARMOR);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        when(data.get(ItemIdentity.KEY, PersistentDataType.STRING)).thenReturn("wallet");
        return item;
    }
}
