package jp.tyokore.kenkoku.presentation.npc;

import jp.tyokore.kenkoku.infrastructure.npc.NpcSpawner;

import java.util.function.Supplier;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemStack;
import jp.tyokore.kenkoku.infrastructure.item.ItemDelivery;

public final class NpcInteractionListener implements Listener {
    private final Supplier<ItemStack> tickets;

    public NpcInteractionListener(Supplier<ItemStack> tickets) {
        this.tickets = tickets;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!NpcSpawner.isManaged(event.getEntity())) return;
        event.setCancelled(true);
        if (event.getDamager() instanceof Player player) {
            ItemDelivery.give(player, tickets.get());
        }
    }
}
