package jp.tyokore.kenkoku.presentation.trade;

import jp.tyokore.kenkoku.application.trade.TradeRequest;
import jp.tyokore.kenkoku.infrastructure.trade.TradeTicket;

import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;
import io.papermc.paper.event.player.PlayerTradeEvent;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantInventory;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import jp.tyokore.kenkoku.infrastructure.npc.NpcSpawner;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MerchantTradeListenerTest {
    private static class Context {
        final Player player = mock(Player.class);
        final Villager npc = mock(Villager.class);
        final MerchantView view = mock(MerchantView.class);
        final MerchantInventory inventory = mock(MerchantInventory.class);
        final PlayerTradeEvent event = mock(PlayerTradeEvent.class);
        final PersistentDataContainer displayData = mock(PersistentDataContainer.class);
        final ArrayList<TradeRequest> processed = new ArrayList<>();
        final MerchantTradeListener listener = new MerchantTradeListener(processed::add);

        Context() {
            when(npc.getUniqueId()).thenReturn(UUID.randomUUID());
            when(npc.getScoreboardTags()).thenReturn(Set.of(NpcSpawner.MANAGED_TAG));
            var npcData = mock(PersistentDataContainer.class);
            when(npc.getPersistentDataContainer()).thenReturn(npcData);
            when(npcData.get(NpcSpawner.ID_KEY, PersistentDataType.INTEGER)).thenReturn(7);
            when(view.merchant()).thenReturn(npc);
            when(view.tradeId(0)).thenReturn(11);
            var open = mock(InventoryView.class);
            when(player.getOpenInventory()).thenReturn(open);
            when(open.getTopInventory()).thenReturn(inventory);
            when(inventory.getMerchant()).thenReturn(npc);
            when(inventory.getSelectedRecipeIndex()).thenReturn(0);
            var ticketData = mock(PersistentDataContainer.class);
            when(ticketData.get(ItemIdentity.KEY, PersistentDataType.STRING)).thenReturn(TradeTicket.IDENTIFIER);
            var ticket = item(ticketData);
            when(inventory.getItem(0)).thenReturn(ticket);
            when(displayData.get(MerchantView.DISPLAY_KEY, PersistentDataType.INTEGER)).thenReturn(11);
            var recipe = mock(MerchantRecipe.class);
            var display = item(displayData);
            when(recipe.getResult()).thenReturn(display);
            when(event.getTrade()).thenReturn(recipe);
            when(event.getPlayer()).thenReturn(player);
            when(event.getMerchant()).thenReturn(npc);
            listener.register(view);
        }
        private ItemStack item(PersistentDataContainer data) {
            var item = mock(ItemStack.class);
            var meta = mock(ItemMeta.class);
            when(item.hasItemMeta()).thenReturn(true);
            when(item.getItemMeta()).thenReturn(meta);
            when(meta.getPersistentDataContainer()).thenReturn(data);
            return item;
        }
    }

    @Test void resolvesPlayerAndServerTradeIdAndCancelsVanillaReward() {
        var c = new Context();
        c.listener.onTrade(c.event);
        verify(c.event).setCancelled(true);
        assertEquals(1, c.processed.size());
        assertSame(c.player, c.processed.getFirst().player());
        assertEquals(7, c.processed.getFirst().npcDefinitionId());
        assertEquals(c.npc.getUniqueId(), c.processed.getFirst().npcEntityId());
        assertEquals(11, c.processed.getFirst().tradeId());
    }

    @Test void rejectsReplacedViewFakeTradeIdAndNonTicketInput() {
        var c = new Context();
        when(c.inventory.getMerchant()).thenReturn(mock(Villager.class));
        c.listener.onTrade(c.event);
        assertTrue(c.processed.isEmpty());
        when(c.inventory.getMerchant()).thenReturn(c.npc);
        when(c.displayData.get(MerchantView.DISPLAY_KEY, PersistentDataType.INTEGER)).thenReturn(999);
        c.listener.onTrade(c.event);
        assertTrue(c.processed.isEmpty());
        when(c.displayData.get(MerchantView.DISPLAY_KEY, PersistentDataType.INTEGER)).thenReturn(11);
        when(c.inventory.getItem(0)).thenReturn(null);
        c.listener.onTrade(c.event);
        assertTrue(c.processed.isEmpty());
    }

    @Test void rejectsUnregisteredMerchantAndOutOfRangeSelection() {
        var c = new Context();
        c.listener.unregister(c.npc);
        c.listener.onTrade(c.event);
        assertTrue(c.processed.isEmpty());
        verify(c.event).setCancelled(true);
        c.listener.register(c.view);
        when(c.inventory.getSelectedRecipeIndex()).thenReturn(9);
        when(c.view.tradeId(9)).thenReturn(null);
        c.listener.onTrade(c.event);
        assertTrue(c.processed.isEmpty());
    }

    @Test void ignoresOrdinaryMerchantsAndCancelledEvents() {
        var c = new Context();
        when(c.npc.getScoreboardTags()).thenReturn(Set.of());
        c.listener.onTrade(c.event);
        verify(c.event, never()).setCancelled(anyBoolean());
        assertTrue(c.processed.isEmpty());
        when(c.npc.getScoreboardTags()).thenReturn(Set.of(NpcSpawner.MANAGED_TAG));
        when(c.event.isCancelled()).thenReturn(true);
        c.listener.onTrade(c.event);
        assertTrue(c.processed.isEmpty());
    }
}
