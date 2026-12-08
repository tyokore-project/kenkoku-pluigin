package jp.tyokore.kenkoku.presentation.item;

import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent;
import java.util.Objects;
import java.util.function.Consumer;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor.Trigger;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.inventory.ItemStack;

/**
 * Detects items with an acquire trigger entering a player's inventory.
 * Item-use features stay in their own listeners.
 */
public final class ItemAcquireListener implements Listener {
    public record Acquisition(Player player, ItemStack item) {}

    private final Consumer<Acquisition> handler;

    public ItemAcquireListener(Consumer<Acquisition> handler) {
        this.handler = Objects.requireNonNull(handler);
    }

    /** Entry point for items the plugin itself gives; event paths call it too. */
    public void acquired(Player player, ItemStack item) {
        if (player == null || item == null) return;
        var embedded = EmbeddedCommandEditor.read(item);
        if (embedded.isEmpty() || embedded.get().trigger() != Trigger.ACQUIRE) return;
        handler.accept(new Acquisition(player, item));
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        acquired(player, event.getItem().getItemStack());
    }

    @EventHandler(ignoreCancelled = true)
    public void onSlotChange(PlayerInventorySlotChangeEvent event) {
        acquired(event.getPlayer(), event.getNewItemStack());
    }
}
