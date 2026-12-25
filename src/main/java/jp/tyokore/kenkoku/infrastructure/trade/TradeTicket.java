package jp.tyokore.kenkoku.infrastructure.trade;

import net.kyori.adventure.text.Component;
import org.bukkit.inventory.ItemStack;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import jp.tyokore.kenkoku.infrastructure.item.SystemItems;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemFactory;

/**
 * The ticket that the custom trade view asks for. Its material is configured,
 * with a spawn egg as the default so the item cannot be a crafting ingredient
 * and is never a banknote.
 */
public final class TradeTicket {
    public static final String IDENTIFIER = "trade_ticket";

    private TradeTicket() {}

    public static ItemStack create() {
        var definition = SystemItems.tradeTicket();
        ItemStack ticket = new ItemStack(definition.material(), 1);
        var meta = ticket.getItemMeta();
        if (meta == null) throw new IllegalArgumentException("Item does not support metadata");
        meta.displayName(Component.text(definition.name()));
        if (!definition.lore().isEmpty()) {
            meta.lore(definition.lore().stream().map(OriginalItemFactory::loreLine).toList());
        }
        ticket.setItemMeta(meta);
        ItemIdentity.set(ticket, IDENTIFIER);
        return ticket;
    }

    public static boolean isTicket(ItemStack item) {
        return IDENTIFIER.equals(ItemIdentity.get(item));
    }
}
