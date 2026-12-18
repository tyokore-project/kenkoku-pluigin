package jp.tyokore.kenkoku.infrastructure.item;

import java.util.HashMap;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ItemDeliveryTest {
    @Test void givesInventoryOverflowAtThePlayersLocationWithoutMutatingTheSource() {
        for (int leftover : new int[]{0, 3, 10}) {
            var player = mock(Player.class);
            var inventory = mock(PlayerInventory.class);
            var world = mock(World.class);
            var location = new Location(world, 1, 2, 3);
            when(player.getInventory()).thenReturn(inventory);
            when(player.getWorld()).thenReturn(world);
            when(player.getLocation()).thenReturn(location);
            var original = mock(ItemStack.class);
            var copy = mock(ItemStack.class);
            when(original.getAmount()).thenReturn(10);
            when(original.clone()).thenReturn(copy);
            var remainder = mock(ItemStack.class);
            when(remainder.getAmount()).thenReturn(leftover);
            var overflow = new HashMap<Integer, ItemStack>();
            if (leftover > 0) overflow.put(0, remainder);
            when(inventory.addItem(copy)).thenReturn(overflow);
            ItemDelivery.give(player, original);
            verify(inventory).addItem(copy);
            verify(inventory, never()).addItem(original);
            if (leftover == 0) verifyNoInteractions(world);
            else verify(world).dropItemNaturally(location, remainder);
            assertEquals(10, original.getAmount());
        }
    }
}
