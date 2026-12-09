package jp.tyokore.kenkoku.presentation.npc;

import java.util.List;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Offer;
import jp.tyokore.kenkoku.presentation.trade.MerchantView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import jp.tyokore.kenkoku.infrastructure.trade.TradeTicket;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NpcTradeListenerTest {
    @Test void buildsTheDisplayListInOrderAndSkipsMissingItems() {
        var npc = new NpcFileDefinition(1, "Shop", NpcFileDefinition.Type.TRADE, null, 1, null, List.of(
                new Offer(10, 0, "minecraft:emerald", null),
                new Offer(11, 1, "miner_potato", null),
                new Offer(12, 2, "unknown", null)));
        ItemStack emerald = mock(ItemStack.class);
        ItemStack potato = mock(ItemStack.class);

        var offers = NpcTradeListener.offers(npc, key -> switch (key) {
            case "minecraft:emerald" -> emerald;
            case "miner_potato" -> potato;
            default -> null;
        });

        assertEquals(List.of(new MerchantView.Offer(10, 0, emerald), new MerchantView.Offer(11, 1, potato)),
                offers);
    }

    @Test void findsAnExistingTicketOnly() {
        assertFalse(NpcTradeListener.hasTicket(new ItemStack[36]));
        ItemStack other = mock(ItemStack.class);
        assertFalse(NpcTradeListener.hasTicket(new ItemStack[] {other}));
        ItemStack ticket = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(ticket.hasItemMeta()).thenReturn(true);
        when(ticket.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        when(data.get(ItemIdentity.KEY, PersistentDataType.STRING)).thenReturn(TradeTicket.IDENTIFIER);
        assertTrue(NpcTradeListener.hasTicket(new ItemStack[] {null, ticket}));
    }
}
