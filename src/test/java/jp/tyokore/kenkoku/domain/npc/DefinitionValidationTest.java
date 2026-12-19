package jp.tyokore.kenkoku.domain.npc;

import java.util.List;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Offer;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition.Type;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DefinitionValidationTest {
    private final TradeFileDefinition quest = new TradeFileDefinition("Quest", Type.QUEST,
            new TradeTerms(10, List.of(new ItemAmount("minecraft:stone", 2))), 3, List.of(), null);

    @Test void separatesDisplayFromCostsAndRewardsAndAllowsUnassignedIds() {
        var offer = new Offer(null, 0, "minecraft:emerald", quest);
        var npc = npc(null, List.of(offer));
        assertNull(npc.id());
        assertNull(offer.tradeId());
        assertEquals(1, quest.limit());
        assertEquals(10, offer.definition().costs().currencyCost());
        assertEquals(3, offer.definition().currencyReward());
        assertEquals("minecraft:emerald", offer.viewItemId());
    }

    @Test void rejectsDuplicateIdsAndDisplaySlotsWithinANpc() {
        var reference = new Offer(5, 1, "minecraft:emerald", null);
        assertThrows(IllegalArgumentException.class,
                () -> npc(1, List.of(reference, new Offer(5, 2, "minecraft:paper", quest))));
        assertThrows(IllegalArgumentException.class,
                () -> npc(1, List.of(reference, new Offer(null, 1, "minecraft:paper", quest))));
        assertThrows(IllegalArgumentException.class, () -> new Offer(null, 0, "minecraft:paper", null));
        // viewName is display-only: it does not change trade identity.
        assertThrows(IllegalArgumentException.class,
                () -> npc(1, List.of(reference, new Offer(5, 2, "minecraft:paper", "別名", null))));
        assertThrows(IllegalArgumentException.class, () -> new Offer(5, 0, "minecraft:paper", " ", null));
        assertThrows(IllegalArgumentException.class, () -> new Offer(5, 0, "minecraft:paper", "", null));
    }

    @Test void validatesRequiredFieldsAndNumbers() {
        assertThrows(IllegalArgumentException.class, () -> npc(0, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Offer(5, 0, "", quest));
        assertThrows(IllegalArgumentException.class,
                () -> new TradeFileDefinition("", Type.SELL, quest.costs(), 0, List.of(), null));
        assertThrows(IllegalArgumentException.class,
                () -> new TradeFileDefinition("Sale", Type.SELL, quest.costs(), -1, List.of(), null));
        assertThrows(IllegalArgumentException.class,
                () -> new TradeFileDefinition("Sale", Type.SELL, quest.costs(), 0, List.of(), 1));
    }

    private NpcFileDefinition npc(Integer id, List<Offer> offers) {
        return new NpcFileDefinition(id, "Trader", NpcFileDefinition.Type.TRADE, null, 1, null, offers);
    }
}
