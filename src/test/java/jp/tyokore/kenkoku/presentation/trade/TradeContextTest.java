package jp.tyokore.kenkoku.presentation.trade;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TradeContextTest {
    private final UUID player = UUID.randomUUID();

    @AfterEach void clear() {
        TradeContext.clear();
    }

    @Test void handsOverTheContextOnlyOnce() {
        var entity = UUID.randomUUID();
        TradeContext.set(player, new TradeContext.Context(3, entity));

        var context = TradeContext.take(player).orElseThrow();
        assertEquals(3, context.npcId());
        assertEquals(entity, context.entityId());
        assertTrue(TradeContext.take(player).isEmpty());
    }

    @Test void rejectsInvalidContexts() {
        assertThrows(IllegalArgumentException.class, () -> new TradeContext.Context(0, UUID.randomUUID()));
        assertThrows(NullPointerException.class, () -> new TradeContext.Context(1, null));
    }
}
