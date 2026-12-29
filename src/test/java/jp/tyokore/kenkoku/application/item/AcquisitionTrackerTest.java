package jp.tyokore.kenkoku.application.item;

import java.util.UUID;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AcquisitionTrackerTest {
    private int tick;
    private final AcquisitionTracker tracker = new AcquisitionTracker(() -> tick);

    @Test void mergesCursorAndDepositThenAllowsRegaining() {
        var player = UUID.randomUUID();
        ItemStack item = item();

        assertTrue(tracker.accept(player, item));
        assertFalse(tracker.accept(player, item));

        tick += AcquisitionTracker.WINDOW_TICKS + 1;
        assertTrue(tracker.accept(player, item));
    }

    @Test void keepsPlayersAndDifferentItemsApart() {
        var player = UUID.randomUUID();
        ItemStack first = item();
        ItemStack second = mock(ItemStack.class);

        assertTrue(tracker.accept(player, first));
        assertTrue(tracker.accept(player, second));
        assertTrue(tracker.accept(UUID.randomUUID(), first));
    }

    @Test void forgettingAPlayerReleasesTheRememberedItem() {
        var player = UUID.randomUUID();
        ItemStack item = item();

        assertTrue(tracker.accept(player, item));
        assertFalse(tracker.accept(player, item));

        tracker.forget(player);
        assertTrue(tracker.accept(player, item));
    }

    private static ItemStack item() {
        ItemStack item = mock(ItemStack.class);
        when(item.clone()).thenReturn(item);
        when(item.isSimilar(any())).thenAnswer(call -> call.getArgument(0) == item);
        return item;
    }
}
