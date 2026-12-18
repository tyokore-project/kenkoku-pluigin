package jp.tyokore.kenkoku.application.item;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.IntSupplier;
import org.bukkit.inventory.ItemStack;

/**
 * Suppresses the second report of one acquisition, such as grabbing an item
 * onto the cursor and then placing it into a slot.
 */
public final class AcquisitionTracker {
    public static final int WINDOW_TICKS = 20;

    private final IntSupplier currentTick;
    private final Map<UUID, Seen> seen = new HashMap<>();

    public AcquisitionTracker(IntSupplier currentTick) {
        this.currentTick = Objects.requireNonNull(currentTick);
    }

    /** True when the player has not acquired a similar item within the window. */
    public boolean accept(UUID player, ItemStack item) {
        Objects.requireNonNull(player);
        Objects.requireNonNull(item);
        int tick = currentTick.getAsInt();
        Seen previous = seen.get(player);
        if (previous != null && tick - previous.tick() <= WINDOW_TICKS && previous.item().isSimilar(item)) {
            return false;
        }
        seen.put(player, new Seen(tick, item.clone()));
        return true;
    }

    /** Releases the remembered item of a player who left the server. */
    public void forget(UUID player) {
        Objects.requireNonNull(player);
        seen.remove(player);
    }

    private record Seen(int tick, ItemStack item) {}
}
