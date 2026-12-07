package jp.tyokore.kenkoku.infrastructure.trade;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;

public final class TradeTicket {
    public static final String IDENTIFIER = "trade_ticket";

    private TradeTicket() {}

    public static ItemStack create() {
        ItemStack ticket = new ItemStack(Material.PAPER, 1);
        var meta = ticket.getItemMeta();
        meta.displayName(Component.text("取引チケット"));
        ticket.setItemMeta(meta);
        ItemIdentity.set(ticket, IDENTIFIER);
        return ticket;
    }
}
