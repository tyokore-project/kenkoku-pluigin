package jp.tyokore.kenkoku.presentation.trade.skript;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LastTradeResultTest {
    @Test void keepsTheMostRecentResultOfEachPlayerSeparately() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();

        TradeSkript.recordResult(first, "SUCCESS");
        TradeSkript.recordResult(second, "INSUFFICIENT_BALANCE");
        TradeSkript.recordResult(first, "QUEST_LIMIT_REACHED");

        assertEquals("QUEST_LIMIT_REACHED", TradeSkript.lastResult(first));
        assertEquals("INSUFFICIENT_BALANCE", TradeSkript.lastResult(second));
        assertNull(TradeSkript.lastResult(UUID.randomUUID()));
    }
}
