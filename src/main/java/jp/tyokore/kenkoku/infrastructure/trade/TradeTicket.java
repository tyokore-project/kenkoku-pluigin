package jp.tyokore.kenkoku.infrastructure.trade;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;

/**
 * The ticket that the custom trade view asks for. A spawn egg is used so the
 * item cannot be a crafting ingredient, and it is never a banknote.
 */
public final class TradeTicket {
    public static final String IDENTIFIER = "trade_ticket";
    public static final Material MATERIAL = Material.WANDERING_TRADER_SPAWN_EGG;

    private TradeTicket() {}

    public static ItemStack create() {
        ItemStack ticket = new ItemStack(MATERIAL, 1);
        var meta = ticket.getItemMeta();
        meta.displayName(Component.text("取引チケット"));
        ticket.setItemMeta(meta);
        ItemIdentity.set(ticket, IDENTIFIER);
        return ticket;
    }

    public static boolean isTicket(ItemStack item) {
        return item != null && item.getType() == MATERIAL && IDENTIFIER.equals(ItemIdentity.get(item));
    }
}
