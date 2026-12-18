package jp.tyokore.kenkoku.presentation.trade;

import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import jp.tyokore.kenkoku.infrastructure.trade.TradeTicket;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TradeTicketListenerTest {
    private final Player player = mock(Player.class);

    @Test void usingATicketRemovesEveryTicket() {
        PlayerInventory inventory = mock(PlayerInventory.class);
        ItemStack ticket = ticket();
        ItemStack other = mock(ItemStack.class);
        when(inventory.getContents()).thenReturn(new ItemStack[] {ticket, other, ticket});
        when(player.getInventory()).thenReturn(inventory);
        var event = mock(PlayerInteractEvent.class);
        when(event.getAction()).thenReturn(Action.RIGHT_CLICK_AIR);
        when(event.getItem()).thenReturn(ticket);
        when(event.getPlayer()).thenReturn(player);

        new TradeTicketListener().onUse(event);

        verify(event).setCancelled(true);
        verify(inventory).setItem(0, null);
        verify(inventory).setItem(2, null);
        verify(inventory, never()).setItem(eq(1), any());
    }

    @Test void ignoresOtherItems() {
        var event = mock(PlayerInteractEvent.class);
        when(event.getAction()).thenReturn(Action.RIGHT_CLICK_AIR);
        when(event.getItem()).thenReturn(mock(ItemStack.class));

        new TradeTicketListener().onUse(event);

        verify(event, never()).setCancelled(anyBoolean());
        verifyNoInteractions(player);
    }

    private static ItemStack ticket() {
        ItemStack item = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(item.getType()).thenReturn(TradeTicket.MATERIAL);
        when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        when(data.get(ItemIdentity.KEY, PersistentDataType.STRING)).thenReturn(TradeTicket.IDENTIFIER);
        return item;
    }
}
