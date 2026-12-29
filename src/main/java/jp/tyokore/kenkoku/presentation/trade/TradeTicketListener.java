package jp.tyokore.kenkoku.presentation.trade;

import jp.tyokore.kenkoku.infrastructure.trade.TradeTicket;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.PlayerInventory;

/** Using a ticket removes every ticket the player holds and spawns nothing. */
public final class TradeTicketListener implements Listener {
    @EventHandler(ignoreCancelled = true)
    public void onUse(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        if (!TradeTicket.isTicket(event.getItem())) return;
        event.setCancelled(true);
        clear(event.getPlayer());
    }

    static int clear(Player player) {
        PlayerInventory inventory = player.getInventory();
        var contents = inventory.getContents();
        int removed = 0;
        for (int slot = 0; slot < contents.length; slot++) {
            if (!TradeTicket.isTicket(contents[slot])) continue;
            inventory.setItem(slot, null);
            removed++;
        }
        return removed;
    }
}
