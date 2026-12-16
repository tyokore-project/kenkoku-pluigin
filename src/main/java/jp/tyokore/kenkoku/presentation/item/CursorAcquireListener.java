package jp.tyokore.kenkoku.presentation.item;

import jp.tyokore.kenkoku.application.item.AcquisitionTracker;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/**
 * Reports items grabbed onto the cursor so acquiring them fires before they are
 * stored. The exact click actions must be re-checked on the real server.
 */
public final class CursorAcquireListener implements Listener {
    private final ItemTriggerListener acquire;
    private final AcquisitionTracker tracker;

    public CursorAcquireListener(ItemTriggerListener acquire, AcquisitionTracker tracker) {
        this.acquire = acquire;
        this.tracker = tracker;
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ItemStack item = switch (event.getAction()) {
            case PICKUP_ALL, PICKUP_HALF, PICKUP_ONE, PICKUP_SOME -> event.getCurrentItem();
            case PLACE_ALL, PLACE_SOME, PLACE_ONE -> event.getCursor();
            default -> null;
        };
        if (item == null) return;
        if (tracker.accept(player.getUniqueId(), item)) acquire.acquired(player, item);
    }
}
