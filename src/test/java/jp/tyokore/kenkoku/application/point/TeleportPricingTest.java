package jp.tyokore.kenkoku.application.point;

import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TeleportPricingTest {
    @Test void addsBasePointDistanceAndRank() {
        var pricing = new TeleportPricing(100, 0.5, 20);

        // 100 + 500 + round(100 * 0.5) + (3 - 1) * 20 = 690
        assertEquals(690, pricing.fee(100, 3, 500));
    }

    @Test void rejectsInvalidInput() {
        var pricing = new TeleportPricing(100, 0.5, 20);
        assertThrows(IllegalArgumentException.class, () -> pricing.fee(-1, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> pricing.fee(1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> pricing.fee(1, 1, -1));
        assertThrows(IllegalArgumentException.class, () -> new TeleportPricing(-1, 0, 0));
    }

    @Test void doesNotOverflow() {
        assertEquals(Long.MAX_VALUE, new TeleportPricing(100, Double.MAX_VALUE, 20).fee(1000, 1, 0));
    }

    @Test void takesTheNpcOption() {
        var pricing = TeleportPricing.from(new NpcFileDefinition.Option(null, false, 300L, 1.0, 5L));

        assertEquals(300, pricing.baseFee());
        assertEquals(0, pricing.perBlock());
        assertEquals(5, pricing.rankStep());
    }
}
