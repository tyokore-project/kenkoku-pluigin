package jp.tyokore.kenkoku.presentation.item;

import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.application.item.AcquisitionTracker;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor.Trigger;
import jp.tyokore.kenkoku.presentation.item.ItemTriggerListener.Acquisition;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ItemTriggerListenerTest {
    private final List<Acquisition> received = new ArrayList<>();
    private final ItemTriggerListener listener = new ItemTriggerListener(received::add, Runnable::run,
            new AcquisitionTracker(() -> 0));
    private final Player player = mock(Player.class);

    {
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
    }

    @Test void pickupSatisfiesPickupAndAcquire() {
        listener.onPickup(pickup(embedded(Trigger.PICKUP)));
        listener.onPickup(pickup(embedded(Trigger.ACQUIRE)));
        listener.onPickup(pickup(embedded(Trigger.USE)));

        assertEquals(2, received.size());
    }

    @Test void pickupConsumeWaitsUntilTheItemIsStored() {
        var deferred = new ArrayList<Runnable>();
        var deferredListener = new ItemTriggerListener(received::add, deferred::add,
                new AcquisitionTracker(() -> 0));

        deferredListener.onPickup(pickup(embedded(Trigger.PICKUP)));
        assertEquals(1, received.size());
        received.get(0).consume().run();

        assertEquals(1, deferred.size());
    }

    @Test void slotChangeOnlySatisfiesAcquire() {
        listener.onSlotChange(slotChange(embedded(Trigger.ACQUIRE)));
        listener.onSlotChange(slotChange(embedded(Trigger.PICKUP)));

        assertEquals(1, received.size());
    }

    @Test void cursorFiresOnGrabAndMoveFiresOnPlace() {
        ItemStack grabbed = embedded(Trigger.CURSOR);
        listener.onInventoryClick(click(InventoryAction.PICKUP_ALL, grabbed, null));
        assertEquals(1, received.size());

        ItemStack placed = embedded(Trigger.MOVE);
        listener.onInventoryClick(click(InventoryAction.PLACE_ALL, null, placed));
        assertEquals(2, received.size());

        listener.onInventoryClick(click(InventoryAction.PLACE_ALL, null, embedded(Trigger.CURSOR)));
        assertEquals(2, received.size());
    }

    @Test void moveFiresForShiftClickAndHotbarSwap() {
        listener.onInventoryClick(click(InventoryAction.MOVE_TO_OTHER_INVENTORY, embedded(Trigger.MOVE), null));
        listener.onInventoryClick(click(InventoryAction.HOTBAR_SWAP, embedded(Trigger.MOVE), null));

        assertEquals(2, received.size());
    }

    @Test void oneItemCanListenToSeveralTriggers() {
        ItemStack item = embedded(Trigger.PICKUP, Trigger.USE);

        listener.onPickup(pickup(item));
        var event = mock(PlayerInteractEvent.class);
        when(event.getAction()).thenReturn(Action.RIGHT_CLICK_AIR);
        when(event.getPlayer()).thenReturn(player);
        when(event.getItem()).thenReturn(item);
        listener.onUse(event);

        assertEquals(2, received.size());
    }

    @Test void useCancelsTheInteraction() {
        ItemStack item = embedded(Trigger.USE);
        var event = mock(PlayerInteractEvent.class);
        when(event.getAction()).thenReturn(Action.RIGHT_CLICK_AIR);
        when(event.getPlayer()).thenReturn(player);
        when(event.getItem()).thenReturn(item);

        listener.onUse(event);

        assertEquals(1, received.size());
        verify(event).setCancelled(true);
    }

    @Test void useSwingsTheMainHand() {
        listener.onUse(useEvent(embedded(Trigger.USE), org.bukkit.inventory.EquipmentSlot.HAND));

        verify(player).swingMainHand();
        verify(player, never()).swingOffHand();
    }

    @Test void useSwingsTheOffHand() {
        listener.onUse(useEvent(embedded(Trigger.USE), org.bukkit.inventory.EquipmentSlot.OFF_HAND));

        verify(player).swingOffHand();
        verify(player, never()).swingMainHand();
    }

    @Test void failedUseSwingsNeitherHandButStillCancels() {
        var failing = new ItemTriggerListener(acquisition -> {
            received.add(acquisition);
            return false;
        }, Runnable::run, new AcquisitionTracker(() -> 0));

        for (var hand : java.util.List.of(org.bukkit.inventory.EquipmentSlot.HAND,
                org.bukkit.inventory.EquipmentSlot.OFF_HAND)) {
            var event = useEvent(embedded(Trigger.USE), hand);
            failing.onUse(event);
            verify(event).setCancelled(true);
        }

        verify(player, never()).swingMainHand();
        verify(player, never()).swingOffHand();
    }

    @Test void dropPassesTheRemovalOfTheDroppedItem() {
        ItemStack item = embedded(Trigger.DROP);
        Item dropped = mock(Item.class);
        when(dropped.getItemStack()).thenReturn(item);
        var event = mock(PlayerDropItemEvent.class);
        when(event.getPlayer()).thenReturn(player);
        when(event.getItemDrop()).thenReturn(dropped);

        listener.onDrop(event);

        assertEquals(1, received.size());
        received.get(0).consume().run();
        verify(dropped).remove();
    }

    @Test void consumeTakesOneItemFromTheInventory() {
        ItemStack item = embedded(Trigger.USE);
        ItemStack one = mock(ItemStack.class);
        when(item.clone()).thenReturn(one);
        org.bukkit.inventory.PlayerInventory inventory = mock(org.bukkit.inventory.PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        var event = mock(PlayerInteractEvent.class);
        when(event.getAction()).thenReturn(Action.RIGHT_CLICK_AIR);
        when(event.getPlayer()).thenReturn(player);
        when(event.getItem()).thenReturn(item);

        listener.onUse(event);
        received.get(0).consume().run();

        verify(one).setAmount(1);
        verify(inventory).removeItem(one);
    }

    @Test void dropConsumeTakesOneFromTheDroppedStack() {
        ItemStack item = embedded(Trigger.DROP);
        when(item.getAmount()).thenReturn(2);
        Item dropped = mock(Item.class);
        when(dropped.getItemStack()).thenReturn(item);
        var event = mock(PlayerDropItemEvent.class);
        when(event.getPlayer()).thenReturn(player);
        when(event.getItemDrop()).thenReturn(dropped);

        listener.onDrop(event);
        received.get(0).consume().run();

        verify(item).setAmount(1);
        verify(dropped).setItemStack(item);
        verify(dropped, never()).remove();
    }

    @Test void quittingReleasesThePlayersRememberedItem() {
        ItemStack item = embedded(Trigger.ACQUIRE);
        when(item.isSimilar(item)).thenReturn(true);
        listener.onInventoryClick(click(InventoryAction.PICKUP_ALL, item, null));
        listener.onInventoryClick(click(InventoryAction.PICKUP_ALL, item, null));
        assertEquals(1, received.size());

        var quit = mock(org.bukkit.event.player.PlayerQuitEvent.class);
        when(quit.getPlayer()).thenReturn(player);
        listener.onQuit(quit);

        listener.onInventoryClick(click(InventoryAction.PICKUP_ALL, item, null));
        assertEquals(2, received.size());
    }

    @Test void ignoresItemsWithoutEmbeddedCommands() {
        listener.acquired(player, mock(ItemStack.class));
        assertTrue(received.isEmpty());
    }

    @Test void ignoresItemsWithBrokenEmbeddedData() {
        ItemStack broken = embedded(Trigger.USE);
        when(broken.getItemMeta().getPersistentDataContainer()
                .get(EmbeddedCommandEditor.TRIGGER_KEY, PersistentDataType.STRING)).thenReturn("UNKNOWN");
        var event = mock(PlayerInteractEvent.class);
        when(event.getAction()).thenReturn(Action.RIGHT_CLICK_AIR);
        when(event.getPlayer()).thenReturn(player);
        when(event.getItem()).thenReturn(broken);

        assertDoesNotThrow(() -> listener.onUse(event));
        assertTrue(received.isEmpty());
        verify(event, never()).setCancelled(true);
    }

    private PlayerInteractEvent useEvent(ItemStack item, org.bukkit.inventory.EquipmentSlot hand) {
        var event = mock(PlayerInteractEvent.class);
        when(event.getAction()).thenReturn(Action.RIGHT_CLICK_AIR);
        when(event.getPlayer()).thenReturn(player);
        when(event.getItem()).thenReturn(item);
        when(event.getHand()).thenReturn(hand);
        return event;
    }

    private InventoryClickEvent click(InventoryAction action, ItemStack current, ItemStack cursor) {
        var event = mock(InventoryClickEvent.class);
        when(event.getWhoClicked()).thenReturn(player);
        when(event.getAction()).thenReturn(action);
        when(event.getCurrentItem()).thenReturn(current);
        when(event.getCursor()).thenReturn(cursor);
        return event;
    }

    private EntityPickupItemEvent pickup(ItemStack stack) {
        Item entity = mock(Item.class);
        when(entity.getItemStack()).thenReturn(stack);
        var event = mock(EntityPickupItemEvent.class);
        when(event.getEntity()).thenReturn(player);
        when(event.getItem()).thenReturn(entity);
        return event;
    }

    private PlayerInventorySlotChangeEvent slotChange(ItemStack stack) {
        var event = mock(PlayerInventorySlotChangeEvent.class);
        when(event.getPlayer()).thenReturn(player);
        when(event.getNewItemStack()).thenReturn(stack);
        return event;
    }

    private static ItemStack embedded(Trigger... triggers) {
        ItemStack item = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        when(data.get(EmbeddedCommandEditor.TRIGGER_KEY, PersistentDataType.STRING)).thenReturn(
                String.join(",", java.util.Arrays.stream(triggers).map(Enum::name).toList()));
        when(data.get(EmbeddedCommandEditor.COMMANDS_KEY, PersistentDataType.STRING)).thenReturn("say hi");
        when(item.clone()).thenReturn(item);
        return item;
    }
}
