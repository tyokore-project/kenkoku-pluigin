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

    @Test void recognizesWalletItemsByTheirIdentifierWhateverTheMaterial() {
        assertTrue(WalletFactory.isWallet(identified(Material.PAPER, "wallet")));
    }

    @Test void rejectsItemsWithoutTheWalletIdentifierEvenWithTheConfiguredMaterial() {
        ItemStack leather = mock(ItemStack.class);
        when(leather.getType()).thenReturn(Material.LEATHER_HORSE_ARMOR);

        assertFalse(WalletFactory.isWallet(leather));
        assertFalse(WalletFactory.isWallet(identified(Material.LEATHER_HORSE_ARMOR, "banknote")));
        assertFalse(WalletFactory.isWallet(null));
    }

    private static ItemStack identified(Material material, String identifier) {
        ItemStack item = mock(ItemStack.class);
        when(item.getType()).thenReturn(material);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        when(data.get(ItemIdentity.KEY, PersistentDataType.STRING)).thenReturn(identifier);
        return item;
    }
}
