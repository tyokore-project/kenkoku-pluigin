package jp.tyokore.kenkoku.presentation.trade;

import java.sql.SQLException;
import java.util.UUID;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.application.trade.TradeRequest;
import jp.tyokore.kenkoku.application.trade.TradeService.Result;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.trade.TradeExecutionCounts;
import jp.tyokore.kenkoku.infrastructure.trade.TradeRecovery;
import jp.tyokore.kenkoku.presentation.trade.event.KenkokuTradeEvent;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TradeEventTest {
    private final PluginManager plugins = mock(PluginManager.class);
    private final Logger logger = mock(Logger.class);
    private final Player player = mock(Player.class);
    private final TradeRequest request = new TradeRequest(player, UUID.randomUUID(), 3, 11);

    @Test void publishesCompletedAndRejectedTradesWithTheirContext() {
        assertEvent(input -> Result.SUCCESS, Result.SUCCESS);
        clearInvocations(plugins);
        assertEvent(input -> Result.INSUFFICIENT_ITEMS, Result.INSUFFICIENT_ITEMS);
    }

    @Test void distinguishesKnownFailureAndUncertainPayment() {
        assertEvent(input -> { throw new SQLException("write failed"); }, Result.EXECUTION_ERROR);
        clearInvocations(plugins);
        assertEvent(input -> { throw new BalanceRepository.SettlementUncertainException(new SQLException()); },
                Result.PAYMENT_UNCERTAIN);
    }

    private void assertEvent(TradeEventDispatcher.Processor processor, Result expected) {
        new TradeEventDispatcher(processor, plugins, logger, mock(TradeRecovery.class), mock(TradeExecutionCounts.class)).accept(request);
        var captured = ArgumentCaptor.forClass(KenkokuTradeEvent.class);
        verify(plugins).callEvent(captured.capture());
        var event = captured.getValue();
        assertSame(player, event.getPlayer());
        assertEquals(3, event.getNpcDefinitionId());
        assertEquals(request.npcEntityId(), event.getNpcEntityId());
        assertEquals(11, event.getTradeId());
        assertEquals(expected, event.getResult());
        assertSame(KenkokuTradeEvent.getHandlerList(), event.getHandlers());
    }
}
