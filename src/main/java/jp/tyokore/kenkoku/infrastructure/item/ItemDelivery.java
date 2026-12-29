package jp.tyokore.kenkoku.infrastructure.item;

import java.util.Objects;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class ItemDelivery {
    private ItemDelivery() {}

    public static void give(Player player, ItemStack item) {
        Objects.requireNonNull(player);
        Objects.requireNonNull(item);
        var overflow = player.getInventory().addItem(item.clone());
        for (ItemStack remainder : overflow.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), remainder);
        }
    }
}
