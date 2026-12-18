package jp.tyokore.kenkoku.presentation.npc;

import jp.tyokore.kenkoku.infrastructure.npc.NpcSpawner;

import java.util.HashMap;
import java.util.Set;
import java.util.function.Supplier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import jp.tyokore.kenkoku.infrastructure.trade.TradeTicket;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NpcInteractionListenerTest {
    @Test void onlyManagedNpcHitByPlayerGivesOneTicketAndCancelsDamage() {
        var npc = mock(Entity.class);
        when(npc.getScoreboardTags()).thenReturn(Set.of(NpcSpawner.MANAGED_TAG));
        var data = mock(PersistentDataContainer.class);
        when(npc.getPersistentDataContainer()).thenReturn(data);
        when(data.get(NpcSpawner.ID_KEY, PersistentDataType.INTEGER)).thenReturn(1);
        var player = mock(Player.class);
        var inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        var ticket = mock(ItemStack.class);
        when(ticket.clone()).thenReturn(ticket);
        when(inventory.addItem(ticket)).thenReturn(new HashMap<>());
        Supplier<ItemStack> tickets = () -> ticket;
        var listener = new NpcInteractionListener(tickets);
        var event = mock(EntityDamageByEntityEvent.class);
        when(event.getEntity()).thenReturn(npc);
        when(event.getDamager()).thenReturn(player);
        listener.onDamage(event);
        verify(event).setCancelled(true);
        verify(inventory).addItem(ticket);
        when(event.getDamager()).thenReturn(mock(Entity.class));
        listener.onDamage(event);
        verify(inventory, times(1)).addItem(ticket);
        when(event.getEntity()).thenReturn(mock(Entity.class));
        clearInvocations(event);
        listener.onDamage(event);
        verify(event, never()).setCancelled(anyBoolean());
    }

    @Test void plainDamageIsCancelledWithoutATicket() {
        var npc = mock(Entity.class);
        when(npc.getScoreboardTags()).thenReturn(Set.of(NpcSpawner.MANAGED_TAG));
        var data = mock(PersistentDataContainer.class);
        when(npc.getPersistentDataContainer()).thenReturn(data);
        when(data.get(NpcSpawner.ID_KEY, PersistentDataType.INTEGER)).thenReturn(1);
        Supplier<ItemStack> tickets = () -> {
            throw new AssertionError("no ticket for plain damage");
        };
        var event = mock(org.bukkit.event.entity.EntityDamageEvent.class);
        when(event.getEntity()).thenReturn(npc);

        new NpcInteractionListener(tickets).onDamage(event);

        verify(event).setCancelled(true);
    }

    @Test void createsIdentifiedTicket() {
        assertEquals(org.bukkit.Material.WANDERING_TRADER_SPAWN_EGG, TradeTicket.MATERIAL);
        var meta = mock(ItemMeta.class);
        var data = mock(PersistentDataContainer.class);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        try (var created = mockConstruction(ItemStack.class, (item, context) -> {
            when(item.getItemMeta()).thenReturn(meta);
            when(item.setItemMeta(meta)).thenReturn(true);
        })) {
            var ticket = TradeTicket.create();
            assertSame(created.constructed().getFirst(), ticket);
            verify(data).set(ItemIdentity.KEY, PersistentDataType.STRING, TradeTicket.IDENTIFIER);
        }
    }
}
