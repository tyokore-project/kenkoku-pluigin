package jp.tyokore.kenkoku.presentation.trade;

import java.util.List;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Merchant;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MerchantViewTest {
    private ItemStack item() {
        var item = mock(ItemStack.class);
        when(item.getAmount()).thenReturn(1);
        when(item.clone()).thenReturn(item);
        var meta = mock(ItemMeta.class);
        when(item.getItemMeta()).thenReturn(meta);
        when(item.setItemMeta(meta)).thenReturn(true);
        when(meta.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        return item;
    }

    @Test void sortsRecipesAndMapsDisplayItemsToServerTradeIds() {
        var merchant = mock(Merchant.class);
        var ticket = item();
        var first = item();
        var second = item();
        var view = new MerchantView(merchant, List.of(new MerchantView.Offer(12, 2, second), new MerchantView.Offer(11, 1, first)), ticket);
        assertSame(merchant, view.merchant());
        assertEquals(11, view.tradeId(0));
        assertEquals(12, view.tradeId(1));
        assertNull(view.tradeId(-1));
        assertNull(view.tradeId(2));
        assertSame(first, view.recipes().get(0).getResult());
        assertEquals(List.of(ticket), view.recipes().get(0).getIngredients());
        assertFalse(view.recipes().get(0).hasExperienceReward());
        verify(merchant).setRecipes(view.recipes());
        verify(first, atLeastOnce()).clone();
        assertThrows(IllegalArgumentException.class, () -> new MerchantView(merchant, List.of(new MerchantView.Offer(11, 0, first), new MerchantView.Offer(11, 1, second)), ticket));
    }
}
