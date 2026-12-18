package jp.tyokore.kenkoku.infrastructure.item;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public final class ItemIdentity {
    public static final NamespacedKey KEY = new NamespacedKey("kenkoku", "original_item_id");

    private ItemIdentity() {}

    public static void set(ItemStack item, String identifier) {
        if (identifier == null || !identifier.matches("[a-z][a-z0-9_]*")) {
            throw new IllegalArgumentException("Item identifier must use snake_case");
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) throw new IllegalArgumentException("Item does not support metadata");
        meta.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, identifier);
        if (!item.setItemMeta(meta)) throw new IllegalArgumentException("Item rejected metadata");
    }

    public static String get(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        return meta == null ? null : meta.getPersistentDataContainer().get(KEY, PersistentDataType.STRING);
    }
}
