package jp.tyokore.kenkoku.presentation.item;

import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent;
import java.util.Objects;
import java.util.function.Consumer;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor.Trigger;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;

/**
 * Detects items whose embedded command trigger matches the event: entering
 * the inventory, being used, consumed or dropped.
 */
public final class ItemTriggerListener implements Listener {
    /** One trigger firing: the item and the optional removal of it afterwards. */
    public record Acquisition(Player player, ItemStack item, Runnable consume) {
        public Acquisition {
            Objects.requireNonNull(player);
            Objects.requireNonNull(item);
            Objects.requireNonNull(consume);
        }
    }

    private final Consumer<Acquisition> handler;
    private final Consumer<Runnable> later;

    /** {@code later} runs a task after the current event, such as on the next tick. */
    public ItemTriggerListener(Consumer<Acquisition> handler, Consumer<Runnable> later) {
        this.handler = Objects.requireNonNull(handler);
        this.later = Objects.requireNonNull(later);
    }

    /** Entry point for items the plugin itself gives; event paths call it too. */
    public void acquired(Player player, ItemStack item) {
        fire(player, item, Trigger.ACQUIRE);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        ItemStack stack = event.getItem().getItemStack();
        // The item is still on the ground during this event, so removal waits until it is stored.
        fire(player, stack, Trigger.PICKUP, Trigger.ACQUIRE,
                () -> later.accept(() -> remove(player, stack)));
    }

    @EventHandler(ignoreCancelled = true)
    public void onSlotChange(PlayerInventorySlotChangeEvent event) {
        fire(event.getPlayer(), event.getNewItemStack(), Trigger.ACQUIRE);
    }

    @EventHandler(ignoreCancelled = true)
    public void onUse(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (fire(event.getPlayer(), event.getItem(), Trigger.USE)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        // The game consumes the item itself, so there is nothing left to remove afterwards.
        fire(event.getPlayer(), event.getItem(), Trigger.CONSUME, () -> { });
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        fire(event.getPlayer(), event.getItemDrop().getItemStack(), Trigger.DROP,
                () -> removeOne(event.getItemDrop()));
    }

    private boolean fire(Player player, ItemStack item, Trigger trigger) {
        return fire(player, item, trigger, () -> remove(player, item));
    }

    /** For events that may satisfy two triggers, such as a pickup satisfying PICKUP or ACQUIRE. */
    private boolean fire(Player player, ItemStack item, Trigger first, Trigger second) {
        return fire(player, item, first, second, () -> remove(player, item));
    }

    private boolean fire(Player player, ItemStack item, Trigger first, Trigger second, Runnable consume) {
        if (player == null || item == null) return false;
        var embedded = EmbeddedCommandEditor.read(item);
        if (embedded.isEmpty()) return false;
        Trigger configured = embedded.get().trigger();
        if (configured != first && configured != second) return false;
        handler.accept(new Acquisition(player, item, consume));
        return true;
    }

    private boolean fire(Player player, ItemStack item, Trigger trigger, Runnable consume) {
        if (player == null || item == null) return false;
        var embedded = EmbeddedCommandEditor.read(item);
        if (embedded.isEmpty() || embedded.get().trigger() != trigger) return false;
        handler.accept(new Acquisition(player, item, consume));
        return true;
    }

    /** Takes one item, not the whole stack, so a stack runs the commands once per item. */
    private static void remove(Player player, ItemStack item) {
        ItemStack one = item.clone();
        one.setAmount(1);
        player.getInventory().removeItem(one);
    }

    private static void removeOne(org.bukkit.entity.Item dropped) {
        ItemStack stack = dropped.getItemStack();
        if (stack.getAmount() <= 1) {
            dropped.remove();
            return;
        }
        stack.setAmount(stack.getAmount() - 1);
        dropped.setItemStack(stack);
    }
}
