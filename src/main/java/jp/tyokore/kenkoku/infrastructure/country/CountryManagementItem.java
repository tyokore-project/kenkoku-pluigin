package jp.tyokore.kenkoku.infrastructure.country;

import java.util.List;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/** The dedicated item a king uses to open the country management GUI. */
public final class CountryManagementItem {
    public static final String IDENTIFIER = "country_management";
    // A normal book has no vanilla right-click screen, unlike a writable book.
    public static final Material MATERIAL = Material.BOOK;

    private CountryManagementItem() {}

    public static ItemStack create() {
        ItemStack item = new ItemStack(MATERIAL);
        apply(item);
        return item;
    }

    static void apply(ItemStack item) {
        var meta = item.getItemMeta();
        if (meta == null) throw new IllegalArgumentException("Item does not support metadata");
        meta.displayName(Component.text("国管理の帳簿"));
        meta.lore(List.of(Component.text("右クリック / タップで国を管理")));
        if (!item.setItemMeta(meta)) throw new IllegalArgumentException("Item rejected metadata");
        ItemIdentity.set(item, IDENTIFIER);
    }

    public static boolean isManagementItem(ItemStack item) {
        return item != null && item.getType() == MATERIAL && IDENTIFIER.equals(ItemIdentity.get(item));
    }
}
