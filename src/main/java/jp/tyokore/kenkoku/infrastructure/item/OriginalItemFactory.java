package jp.tyokore.kenkoku.infrastructure.item;

import java.util.Objects;
import jp.tyokore.kenkoku.domain.item.OriginalItemDefinitions.Definition;
import jp.tyokore.kenkoku.domain.item.OriginalItemDefinitions.Enchantment;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/** Builds an original item from its stored definition. */
public final class OriginalItemFactory {
    public ItemStack create(Definition definition) {
        ItemStack item = new ItemStack(material(definition.material()));
        apply(item, definition);
        return item;
    }

    static void apply(ItemStack item, Definition definition) {
        Objects.requireNonNull(item);
        Objects.requireNonNull(definition);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) throw new IllegalArgumentException("Item does not support metadata");
        meta.displayName(Component.text(definition.displayName()));
        meta.lore(definition.lore().stream().map(Component::text).toList());
        var data = meta.getPersistentDataContainer();
        for (var entry : definition.customData().entrySet()) {
            NamespacedKey key = NamespacedKey.fromString(entry.getKey());
            if (key == null) throw new IllegalArgumentException("Invalid data key " + entry.getKey());
            data.set(key, PersistentDataType.STRING, entry.getValue());
        }
        for (Enchantment enchantment : definition.enchantments()) {
            meta.addEnchant(enchantment(enchantment.key()), enchantment.level(), true);
        }
        if (!item.setItemMeta(meta)) throw new IllegalArgumentException("Item rejected metadata");
        ItemIdentity.set(item, definition.identifier());
    }

    public static Material material(String key) {
        Material material = Material.matchMaterial(key);
        if (material == null) throw new IllegalArgumentException("Unknown material " + key);
        return material;
    }

    static org.bukkit.enchantments.Enchantment enchantment(String key) {
        NamespacedKey namespaced = NamespacedKey.fromString(key);
        var value = namespaced == null ? null : Registry.ENCHANTMENT.get(namespaced);
        if (value == null) throw new IllegalArgumentException("Unknown enchantment " + key);
        return value;
    }
}
