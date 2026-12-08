package jp.tyokore.kenkoku.presentation.item;

import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent;
import java.util.ArrayList;
import java.util.List;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor;
import jp.tyokore.kenkoku.presentation.item.ItemAcquireListener.Acquisition;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ItemAcquireListenerTest {
    private final List<Acquisition> received = new ArrayList<>();
    private final ItemAcquireListener listener = new ItemAcquireListener(received::add);
    private final Player player = mock(Player.class);

    @Test void detectsPickedUpItems() {
        ItemStack item = embedded();
        Item itemEntity = mock(Item.class);
        when(itemEntity.getItemStack()).thenReturn(item);
        var event = mock(EntityPickupItemEvent.class);
        when(event.getEntity()).thenReturn(player);
        when(event.getItem()).thenReturn(itemEntity);

        listener.onPickup(event);

        assertEquals(List.of(new Acquisition(player, item)), received);
    }

    @Test void detectsSlotChangesAndSystemGrants() {
        ItemStack item = embedded();
        var event = mock(PlayerInventorySlotChangeEvent.class);
        when(event.getPlayer()).thenReturn(player);
        when(event.getNewItemStack()).thenReturn(item);

        listener.onSlotChange(event);
        listener.acquired(player, item);

        assertEquals(2, received.size());
    }

    @Test void ignoresItemsWithoutEmbeddedCommands() {
        ItemStack plain = mock(ItemStack.class);
        listener.acquired(player, plain);
        assertTrue(received.isEmpty());
    }

    @Test void ignoresPickupsByNonPlayers() {
        var event = mock(EntityPickupItemEvent.class);
        when(event.getEntity()).thenReturn(mock(org.bukkit.entity.Zombie.class));

        listener.onPickup(event);

        assertTrue(received.isEmpty());
        verify(event, never()).getItem();
    }

    private static ItemStack embedded() {
        ItemStack item = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        when(data.get(EmbeddedCommandEditor.TRIGGER_KEY, PersistentDataType.STRING)).thenReturn("ACQUIRE");
        when(data.get(EmbeddedCommandEditor.COMMANDS_KEY, PersistentDataType.STRING)).thenReturn("say hi");
        return item;
    }
}
