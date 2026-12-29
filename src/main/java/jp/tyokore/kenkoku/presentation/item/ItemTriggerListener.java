package jp.tyokore.kenkoku.presentation.item;

import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;
import jp.tyokore.kenkoku.application.item.AcquisitionTracker;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor.Trigger;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

/**
 * Detects items whose embedded triggers match the event: entering the
 * inventory, cursor moves, inventory moves, use, consumption or dropping.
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

    /** Trigger matched and the handler ran; {@code FAILED} also matched, but nothing ran successfully. */
    private enum FireResult { NO_MATCH, FAILED, SUCCEEDED }

    private final Predicate<Acquisition> handler;
    private final Consumer<Runnable> later;
    private final AcquisitionTracker tracker;

    /**
     * The handler returns whether execution succeeded; {@code later} runs a task
     * after the current event, such as on the next tick. {@code tracker} suppresses
     * the legacy acquire duplicate from cursor clicks.
     */
    public ItemTriggerListener(Predicate<Acquisition> handler, Consumer<Runnable> later, AcquisitionTracker tracker) {
        this.handler = Objects.requireNonNull(handler);
        this.later = Objects.requireNonNull(later);
        this.tracker = Objects.requireNonNull(tracker);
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
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ItemStack current = event.getCurrentItem();
        ItemStack cursor = event.getCursor();
        switch (event.getAction()) {
            case PICKUP_ALL, PICKUP_HALF, PICKUP_ONE, PICKUP_SOME -> {
                legacyAcquire(player, current);
                fire(player, current, Trigger.CURSOR);
            }
            case PLACE_ALL, PLACE_SOME, PLACE_ONE, SWAP_WITH_CURSOR, COLLECT_TO_CURSOR -> {
                legacyAcquire(player, cursor);
                fire(player, cursor, Trigger.MOVE);
            }
            case MOVE_TO_OTHER_INVENTORY, HOTBAR_SWAP, HOTBAR_MOVE_AND_READD -> {
                legacyAcquire(player, current);
                fire(player, current, Trigger.MOVE);
            }
            default -> { }
        }
    }

    /** The old acquire behaviour on cursor clicks, kept for existing items and deduplicated. */
    private void legacyAcquire(Player player, ItemStack item) {
        if (item == null) return;
        if (tracker.accept(player.getUniqueId(), item)) fire(player, item, Trigger.ACQUIRE);
    }

    @EventHandler(ignoreCancelled = true)
    public void onUse(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        var result = fire(event.getPlayer(), event.getItem(), Trigger.USE);
        if (result == FireResult.NO_MATCH) return;
        event.setCancelled(true);
        if (result == FireResult.SUCCEEDED) swing(event);
    }

    /** The vanilla use animation, so a successful trigger feels used. */
    private static void swing(PlayerInteractEvent event) {
        if (event.getHand() == org.bukkit.inventory.EquipmentSlot.OFF_HAND) {
            event.getPlayer().swingOffHand();
        } else {
            event.getPlayer().swingMainHand();
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        // The game consumes the item itself, so there is nothing left to remove afterwards.
        fire(event.getPlayer(), event.getItem(), Trigger.CONSUME, () -> { });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        tracker.forget(event.getPlayer().getUniqueId());
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        fire(event.getPlayer(), event.getItemDrop().getItemStack(), Trigger.DROP,
                () -> removeOne(event.getItemDrop()));
    }

    private FireResult fire(Player player, ItemStack item, Trigger trigger) {
        return fire(player, item, trigger, () -> remove(player, item));
    }

    /** For events that may satisfy two triggers, such as a pickup satisfying PICKUP or ACQUIRE. */
    private FireResult fire(Player player, ItemStack item, Trigger first, Trigger second) {
        return fire(player, item, first, second, () -> remove(player, item));
    }

    private FireResult fire(Player player, ItemStack item, Trigger first, Trigger second, Runnable consume) {
        if (player == null || item == null) return FireResult.NO_MATCH;
        var embedded = read(item);
        if (embedded.isEmpty()) return FireResult.NO_MATCH;
        var triggers = embedded.get().triggers();
        if (!triggers.contains(first) && !triggers.contains(second)) return FireResult.NO_MATCH;
        return handler.test(new Acquisition(player, item, consume)) ? FireResult.SUCCEEDED : FireResult.FAILED;
    }

    private FireResult fire(Player player, ItemStack item, Trigger trigger, Runnable consume) {
        if (player == null || item == null) return FireResult.NO_MATCH;
        var embedded = read(item);
        if (embedded.isEmpty() || !embedded.get().triggers().contains(trigger)) return FireResult.NO_MATCH;
        return handler.test(new Acquisition(player, item, consume)) ? FireResult.SUCCEEDED : FireResult.FAILED;
    }

    /** A damaged item must not break every inventory event of the player holding it. */
    private static java.util.Optional<EmbeddedCommandEditor.EmbeddedCommand> read(ItemStack item) {
        try {
            return EmbeddedCommandEditor.read(item);
        } catch (IllegalArgumentException broken) {
            return java.util.Optional.empty();
        }
    }

    /** Takes one item, not the whole stack, from the cursor first or else the inventory. */
    private static void remove(Player player, ItemStack item) {
        var view = player.getOpenInventory();
        if (view != null) {
            ItemStack cursor = view.getCursor();
            if (cursor != null && cursor.isSimilar(item)) {
                if (cursor.getAmount() <= 1) {
                    view.setCursor(null);
                } else {
                    cursor.setAmount(cursor.getAmount() - 1);
                    view.setCursor(cursor);
                }
                return;
            }
        }
        ItemStack one = item.clone();
        one.setAmount(1);
        player.getInventory().removeItem(one);
    }

    private static void removeOne(Item dropped) {
        ItemStack stack = dropped.getItemStack();
        if (stack.getAmount() <= 1) {
            dropped.remove();
            return;
        }
        stack.setAmount(stack.getAmount() - 1);
        dropped.setItemStack(stack);
    }
}
