package jp.tyokore.kenkoku.infrastructure.item;

import java.util.Objects;
import jp.tyokore.kenkoku.domain.item.OriginalItemDefinitions.Definition;
import jp.tyokore.kenkoku.domain.item.OriginalItemDefinitions.Enchantment;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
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
        meta.lore(definition.lore().stream().map(OriginalItemFactory::loreLine).toList());
        var data = meta.getPersistentDataContainer();
        for (var entry : definition.customData().entrySet()) {
            NamespacedKey key = NamespacedKey.fromString(entry.getKey());
            if (key == null) throw new IllegalArgumentException("Invalid data key " + entry.getKey());
            setData(data, key, entry.getValue());
        }
        for (Enchantment enchantment : definition.enchantments()) {
            meta.addEnchant(enchantment(enchantment.key()), enchantment.level(), true);
        }
        if (!item.setItemMeta(meta)) throw new IllegalArgumentException("Item rejected metadata");
        ItemIdentity.set(item, definition.identifier());
    }

    /**
     * Lore text where {@code [key.use]} tokens become the client's own key name,
     * so keyboard, phone and controller players all read what to press.
     */
    public static Component loreLine(String line) {
        var pattern = java.util.regex.Pattern.compile("\\[key\\.([a-z0-9_.]+)]");
        var matcher = pattern.matcher(line);
        var component = Component.text("").color(NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false);
        int last = 0;
        while (matcher.find()) {
            if (matcher.start() > last) component = component.append(Component.text(line.substring(last, matcher.start())));
            component = component.append(Component.keybind("key." + matcher.group(1)));
            last = matcher.end();
        }
        if (last < line.length()) component = component.append(Component.text(line.substring(last)));
        return component;
    }

    /**
     * Values are stored as text unless they start with {@code integer:},
     * {@code long:} or {@code byte:}, so special items keep the data type their
     * readers expect.
     */
    public static void setData(org.bukkit.persistence.PersistentDataContainer data, NamespacedKey key, String value) {
        if (value.startsWith("integer:")) {
            data.set(key, PersistentDataType.INTEGER, Integer.parseInt(value.substring("integer:".length())));
        } else if (value.startsWith("long:")) {
            data.set(key, PersistentDataType.LONG, Long.parseLong(value.substring("long:".length())));
        } else if (value.startsWith("byte:")) {
            data.set(key, PersistentDataType.BYTE, Byte.parseByte(value.substring("byte:".length())));
        } else {
            data.set(key, PersistentDataType.STRING, value);
        }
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
