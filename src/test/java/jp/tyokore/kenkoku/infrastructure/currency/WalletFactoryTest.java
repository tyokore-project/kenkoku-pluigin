package jp.tyokore.kenkoku.infrastructure.currency;

import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class WalletFactoryTest {
    @Test void createsLeatherHorseArmorWithOnlyTheWalletIdentifier() {
        assertEquals(Material.LEATHER_HORSE_ARMOR, jp.tyokore.kenkoku.infrastructure.item.SystemItems.wallet().material());
        ItemStack item = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(item.getItemMeta()).thenReturn(meta);
        when(item.setItemMeta(meta)).thenReturn(true);
        when(meta.getPersistentDataContainer()).thenReturn(data);

        WalletFactory.apply(item);

        verify(meta).displayName(Component.text("お財布"));
        verify(data).set(eq(ItemIdentity.KEY), eq(PersistentDataType.STRING), eq("wallet"));
        verifyNoMoreInteractions(data);
    }

    @Test void recognizesOnlyWalletItems() {
        ItemStack wallet = mock(ItemStack.class);
        when(wallet.getType()).thenReturn(Material.LEATHER_HORSE_ARMOR);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(wallet.hasItemMeta()).thenReturn(true);
        when(wallet.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        when(data.get(ItemIdentity.KEY, PersistentDataType.STRING)).thenReturn("wallet");

        assertTrue(WalletFactory.isWallet(wallet));
        assertFalse(WalletFactory.isWallet(null));
        ItemStack paper = mock(ItemStack.class);
        when(paper.getType()).thenReturn(Material.PAPER);
        assertFalse(WalletFactory.isWallet(paper));
    }
}
