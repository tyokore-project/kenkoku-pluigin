package jp.tyokore.kenkoku.presentation.point;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TeleportContextTest {
    private final UUID player = UUID.randomUUID();

    @AfterEach void clear() {
        TeleportContext.clear();
    }

    @Test void peeksWithoutConsumingAndTakeClears() {
        TeleportContext.set(player, new TeleportContext.Context(3, -1, false));

        var peeked = TeleportContext.peek(player).orElseThrow();
        assertEquals(3, peeked.npcId());
        assertEquals(-1, peeked.radius());
        assertFalse(peeked.distancePricing());
        assertTrue(TeleportContext.peek(player).isPresent());

        assertTrue(TeleportContext.take(player).isPresent());
        assertTrue(TeleportContext.peek(player).isEmpty());
    }

    @Test void rejectsInvalidContexts() {
        assertThrows(IllegalArgumentException.class, () -> new TeleportContext.Context(0, 10, true));
        assertThrows(IllegalArgumentException.class, () -> new TeleportContext.Context(1, -2, true));
    }
}
