package jp.tyokore.kenkoku.presentation.currency;

import java.util.OptionalLong;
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

class WalletAmountTest {
    private final WalletUseListener listener = new WalletUseListener(
            mock(jp.tyokore.kenkoku.application.currency.WalletService.class));
    private final UUID player = UUID.randomUUID();

    @Test void cyclesAllStagesAndWraps() {
        ItemStack wallet = wallet();
        for (long expected : WalletUseListener.AMOUNTS) {
            assertEquals(OptionalLong.of(expected), listener.use(player, wallet, true));
        }
        assertEquals(OptionalLong.of(1), listener.use(player, wallet, true));
        assertEquals(OptionalLong.of(1), listener.use(UUID.randomUUID(), wallet, true));
    }

    @Test void ignoresOtherItemsAndNormalUse() {
        ItemStack wallet = wallet();
        listener.use(player, wallet, true);

        assertTrue(listener.use(player, wallet, false).isEmpty());
        assertTrue(listener.use(player, mock(ItemStack.class), true).isEmpty());
        assertEquals(1, listener.amount(player));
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
