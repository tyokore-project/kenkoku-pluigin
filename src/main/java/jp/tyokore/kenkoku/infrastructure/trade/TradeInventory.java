package jp.tyokore.kenkoku.infrastructure.trade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;

public final class TradeInventory {
    private TradeInventory() {}

    public static Optional<Plan> prepare(PlayerInventory inventory, List<ItemAmount> costs) {
        ItemStack[] before = copy(inventory.getStorageContents());
        ItemStack[] after = copy(before);
        var required = new HashMap<String, Long>();
        for (ItemAmount cost : costs) required.merge(cost.key(), (long) cost.amount(), Math::addExact);
        for (int slot = 0; slot < after.length; slot++) {
            ItemStack item = after[slot];
            if (empty(item)) continue;
            String key = key(item);
            long need = required.getOrDefault(key, 0L);
            int taken = (int) Math.min(need, item.getAmount());
            if (taken == 0) continue;
            required.put(key, need - taken);
            if (taken == item.getAmount()) after[slot] = null;
            else item.setAmount(item.getAmount() - taken);
        }
        if (required.values().stream().anyMatch(remaining -> remaining > 0)) return Optional.empty();
        return Optional.of(new Plan(inventory, before, after));
    }

    private static boolean empty(ItemStack item) {
        return item == null || item.getAmount() <= 0 || item.getType().isAir();
    }

    private static String key(ItemStack item) {
        String original = ItemIdentity.get(item);
        return original == null ? item.getType().getKey().toString() : original;
    }

    private static ItemStack[] copy(ItemStack[] items) {
        ItemStack[] copy = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) if (!empty(items[i])) copy[i] = items[i].clone();
        return copy;
    }

    private static boolean same(ItemStack[] left, ItemStack[] right) {
        if (left.length != right.length) return false;
        for (int i = 0; i < left.length; i++) {
            if (empty(left[i]) || empty(right[i])) {
                if (empty(left[i]) != empty(right[i])) return false;
            } else if (left[i].getAmount() != right[i].getAmount() || !left[i].isSimilar(right[i])) return false;
        }
        return true;
    }

    public static final class Plan {
        private final PlayerInventory inventory;
        private final ItemStack[] before;
        private final ItemStack[] after;
        private final boolean changed;
        private boolean used;
        private boolean applied;
        private boolean restored;

        private Plan(PlayerInventory inventory, ItemStack[] before, ItemStack[] after) {
            this.inventory = inventory;
            this.before = before;
            this.after = after;
            this.changed = !same(before, after);
        }

        public List<ItemAmount> available() {
            var available = new ArrayList<ItemAmount>();
            for (ItemStack item : before) if (!empty(item)) available.add(new ItemAmount(key(item), item.getAmount()));
            return List.copyOf(available);
        }

        public boolean apply() {
            if (used) throw new IllegalStateException("Inventory plan already used");
            used = true;
            if (!changed) { applied = true; return true; }
            if (!same(inventory.getStorageContents(), before)) return false;
            try {
                inventory.setStorageContents(copy(after));
                applied = true;
                return true;
            } catch (RuntimeException | Error failure) {
                try { inventory.setStorageContents(copy(before)); }
                catch (RuntimeException | Error recovery) { failure.addSuppressed(recovery); }
                throw failure;
            }
        }

        public void rollback() {
            if (!applied || restored || !changed) return;
            if (!same(inventory.getStorageContents(), after)) throw new IllegalStateException("Inventory changed before rollback");
            inventory.setStorageContents(copy(before));
            restored = true;
        }
    }
}
