package jp.tyokore.kenkoku.infrastructure.country;

import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemFactory;
import jp.tyokore.kenkoku.infrastructure.item.SystemItems;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.ItemStack;

public final class GuestInvitationItem {
    public static final String IDENTIFIER = "guest_invitation";

    private GuestInvitationItem() {}

    public static ItemStack create() {
        var definition = SystemItems.guestInvitation();
        ItemStack item = new ItemStack(definition.material());
        apply(item);
        return item;
    }

    static void apply(ItemStack item) {
        var definition = SystemItems.guestInvitation();
        var meta = item.getItemMeta();
        if (meta == null) throw new IllegalArgumentException("Item does not support metadata");
        meta.displayName(Component.text(definition.name()));
        if (!definition.lore().isEmpty()) {
            meta.lore(definition.lore().stream().map(OriginalItemFactory::loreLine).toList());
        }
        if (!item.setItemMeta(meta)) throw new IllegalArgumentException("Item rejected metadata");
        ItemIdentity.set(item, IDENTIFIER);
    }

    public static boolean isGuestInvitationItem(ItemStack item) {
        return IDENTIFIER.equals(ItemIdentity.get(item));
    }
}
