package jp.tyokore.kenkoku.presentation.currency;

import java.util.UUID;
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
    private final WalletBalanceDisplay display = new WalletBalanceDisplay();
    private final UUID player = UUID.randomUUID();

    @Test void showsWhileEitherHandHoldsAWallet() {
        ItemStack wallet = wallet();
        ItemStack plain = mock(ItemStack.class);

        assertTrue(display.update(player, true, wallet, plain));
        assertTrue(display.update(player, true, plain, wallet));
        assertTrue(display.update(player, true, wallet, wallet));
        assertFalse(display.update(player, true, plain, plain));
        assertFalse(display.isShowing(player));
    }

    @Test void stopsAfterSwitchingAwayLeavingOrLosingTheWallet() {
        ItemStack wallet = wallet();
        ItemStack plain = mock(ItemStack.class);
        ItemStack empty = mock(ItemStack.class);
        assertTrue(display.update(player, true, wallet, empty));

        assertFalse(display.update(player, true, plain, plain));
        assertFalse(display.isShowing(player));

        assertTrue(display.update(player, true, wallet, empty));
        assertFalse(display.update(player, false, wallet, empty));
        assertFalse(display.isShowing(player));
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
