package jp.tyokore.kenkoku.infrastructure.point;

import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemFactory;
import jp.tyokore.kenkoku.infrastructure.item.SystemItems;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.ItemStack;

/** The item spent to register the player's current location as a point. */
public final class PointRegistrationItem {
    public static final String IDENTIFIER = "point_register";

    private PointRegistrationItem() {}

    public static ItemStack create() {
        var definition = SystemItems.pointRegister();
        ItemStack item = new ItemStack(definition.material());
        apply(item);
        return item;
    }

    static void apply(ItemStack item) {
        var definition = SystemItems.pointRegister();
        var meta = item.getItemMeta();
        if (meta == null) throw new IllegalArgumentException("Item does not support metadata");
        meta.displayName(Component.text(definition.name()));
        if (!definition.lore().isEmpty()) {
            meta.lore(definition.lore().stream().map(OriginalItemFactory::loreLine).toList());
        }
        if (!item.setItemMeta(meta)) throw new IllegalArgumentException("Item rejected metadata");
        ItemIdentity.set(item, IDENTIFIER);
    }

    public static boolean isRegistrationItem(ItemStack item) {
        return IDENTIFIER.equals(ItemIdentity.get(item));
    }
}
