package jp.tyokore.kenkoku.infrastructure.trade;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;
import static jp.tyokore.kenkoku.infrastructure.item.TestItems.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TradeInventoryPlanTest {
    @Test void consumesAcrossStacksAndRollsBackWithoutTouchingOtherItems() {
        var first = stack(Material.STONE, 2, null);
        var second = stack(Material.STONE, 3, null);
        var inventory = inventory(first, second, stack(Material.DIAMOND, 1, null));
        var plan = TradeInventory.prepare(inventory, List.of(new ItemAmount("minecraft:stone", 4))).orElseThrow();
        assertEquals(2, inventory.getStorageContents()[0].getAmount());
        assertTrue(plan.apply());
        assertNull(inventory.getStorageContents()[0]);
        assertEquals(1, inventory.getStorageContents()[1].getAmount());
        assertEquals("minecraft:diamond", inventory.getStorageContents()[2].getType().getKey().toString());
        assertEquals(2, first.getAmount());
        assertEquals(3, second.getAmount());
        assertThrows(IllegalStateException.class, plan::apply);
        plan.rollback();
        plan.rollback();
        assertEquals(2, inventory.getStorageContents()[0].getAmount());
        assertEquals(3, inventory.getStorageContents()[1].getAmount());
    }

    @Test void rejectsInsufficientItemsAndDoesNotSpendOriginalItemAsVanilla() {
        var inventory = inventory(stack(Material.POTATO, 8, "miner_potato"));
        assertTrue(TradeInventory.prepare(inventory, List.of(new ItemAmount("minecraft:potato", 1))).isEmpty());
        assertTrue(TradeInventory.prepare(inventory, List.of(new ItemAmount("miner_potato", 9))).isEmpty());
        assertTrue(TradeInventory.prepare(inventory, List.of(new ItemAmount("miner_potato", 8))).isPresent());
        verify(inventory, never()).setStorageContents(any(ItemStack[].class));
    }

    @Test void emptyCostDoesNotRewriteInventory() {
        var inventory = inventory(stack(Material.STONE, 4, null));
        var plan = TradeInventory.prepare(inventory, List.of()).orElseThrow();
        assertTrue(plan.apply());
        plan.rollback();
        verify(inventory, never()).setStorageContents(any(ItemStack[].class));
    }

    @Test void rejectsStaleSnapshotAndProtectsExternalChangesOnRollback() {
        var inventory = inventory(stack(Material.STONE, 4, null));
        var plan = TradeInventory.prepare(inventory, List.of(new ItemAmount("minecraft:stone", 2))).orElseThrow();
        inventory.setStorageContents(new ItemStack[]{stack(Material.DIAMOND, 1, null)});
        assertFalse(plan.apply());
        assertEquals("minecraft:diamond", inventory.getStorageContents()[0].getType().getKey().toString());
        var next = TradeInventory.prepare(inventory, List.of(new ItemAmount("minecraft:diamond", 1))).orElseThrow();
        assertTrue(next.apply());
        inventory.setStorageContents(new ItemStack[]{stack(Material.GOLD_INGOT, 1, null)});
        assertThrows(IllegalStateException.class, next::rollback);
        assertEquals("minecraft:gold_ingot", inventory.getStorageContents()[0].getType().getKey().toString());
    }
}
