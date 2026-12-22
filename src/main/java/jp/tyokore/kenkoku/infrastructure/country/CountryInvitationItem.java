package jp.tyokore.kenkoku.infrastructure.country;

import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemFactory;
import jp.tyokore.kenkoku.infrastructure.item.SystemItems;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.ItemStack;

/** The dedicated item an invited player uses to reopen the invitation list. */
public final class CountryInvitationItem {
    public static final String IDENTIFIER = "country_invitation";

    private CountryInvitationItem() {}

    public static ItemStack create() {
        var definition = SystemItems.countryInvitation();
        ItemStack item = new ItemStack(definition.material());
        apply(item);
        return item;
    }

    static void apply(ItemStack item) {
        var definition = SystemItems.countryInvitation();
        var meta = item.getItemMeta();
        if (meta == null) throw new IllegalArgumentException("Item does not support metadata");
        meta.displayName(Component.text(definition.name()));
        if (!definition.lore().isEmpty()) {
            meta.lore(definition.lore().stream().map(OriginalItemFactory::loreLine).toList());
        }
        if (!item.setItemMeta(meta)) throw new IllegalArgumentException("Item rejected metadata");
        ItemIdentity.set(item, IDENTIFIER);
    }

    public static boolean isInvitationItem(ItemStack item) {
        return IDENTIFIER.equals(ItemIdentity.get(item));
    }
}
