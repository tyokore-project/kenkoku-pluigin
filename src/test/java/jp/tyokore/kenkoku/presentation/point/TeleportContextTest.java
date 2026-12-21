package jp.tyokore.kenkoku.presentation.point;

import java.util.UUID;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TeleportContextTest {
    private final UUID player = UUID.randomUUID();

    @AfterEach void clear() {
        TeleportContext.clear();
    }

    @Test void peeksWithoutConsumingAndTakeClears() {
        TeleportContext.set(player, new TeleportContext.Context(3, new NpcFileDefinition.Option(-1.0, false)));

        var peeked = TeleportContext.peek(player).orElseThrow();
        assertEquals(3, peeked.npcId());
        assertEquals(-1, peeked.option().effectivePointRadius());
        assertFalse(peeked.option().effectiveDistancePricing());
        assertTrue(TeleportContext.peek(player).isPresent());

        assertTrue(TeleportContext.take(player).isPresent());
        assertTrue(TeleportContext.peek(player).isEmpty());
    }

    @Test void rejectsInvalidContexts() {
        assertThrows(IllegalArgumentException.class,
                () -> new TeleportContext.Context(0, NpcFileDefinition.Option.EMPTY));
        assertThrows(NullPointerException.class, () -> new TeleportContext.Context(1, null));
    }
}
