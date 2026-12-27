package jp.tyokore.kenkoku.presentation.trade;

import java.sql.SQLException;
import java.util.UUID;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.application.trade.TradeRequest;
import jp.tyokore.kenkoku.application.trade.TradeService;
import jp.tyokore.kenkoku.application.trade.TradeService.Result;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.trade.TradeExecutionCounts;
import jp.tyokore.kenkoku.infrastructure.trade.TradeRecovery;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TradeEventDispatcherTest {
    private final TradeExecutionCounts counts = mock(TradeExecutionCounts.class);
    private final Player player = mock(Player.class);
    private final PluginManager plugins = mock(PluginManager.class);
    private final TradeRecovery recovery = mock(TradeRecovery.class);
    private final TradeRequest request = new TradeRequest(player, UUID.randomUUID(), 1, 10);

    {
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
    }

    @Test void retriesOnlyTheCountAndPreservesSuccessEvenIfBothWritesFail() throws Exception {
        var processor = mock(TradeEventDispatcher.Processor.class);
        when(processor.execute(request)).thenReturn(Result.SUCCESS);
        doThrow(new SQLException("offline")).when(counts).increment(10);
        var dispatcher = new TradeEventDispatcher(processor, plugins, mock(Logger.class), recovery, counts);

        assertEquals(Result.SUCCESS, dispatcher.run(request));
        verify(processor).execute(request);
        verify(counts, times(2)).increment(10);
        verify(recovery).resolve(player.getUniqueId(), 10);
        verify(plugins).callEvent(any());
    }

    @Test void countsOnlyCompletedTrades() throws Exception {
        for (var result : Result.values()) {
            var dispatcher = new TradeEventDispatcher(r -> result, plugins, mock(Logger.class), recovery, counts);
            dispatcher.run(request);
            verify(counts, times(result == Result.SUCCESS ? 1 : 0)).increment(10);
            clearInvocations(counts);
        }
    }

    @Test void tellsThePlayerWhyTheTradeFailed() {
        var dispatcher = new TradeEventDispatcher(r -> Result.QUEST_LIMIT_REACHED, plugins, mock(Logger.class), recovery, counts);

        dispatcher.accept(request);

        verify(player).sendMessage(contains("回数上限"));
        verify(plugins).callEvent(any());
    }

    @Test void missingNpcBeforeSettlementDoesNotRequireRecovery() throws Exception {
        var definitions = mock(jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository.class);
        var trades = mock(TradeService.class);
        var processor = new StoredTradeProcessor(definitions, null, null, trades);
        var dispatcher = new TradeEventDispatcher(processor, plugins, mock(Logger.class), recovery, counts);
        assertEquals(Result.EXECUTION_ERROR, dispatcher.run(request));
        verifyNoInteractions(trades);
        verify(recovery).resolve(player.getUniqueId(), 10);
    }

    @Test void unexpectedFailureKeepsTheWriteAheadRecord() throws Exception {
        var dispatcher = new TradeEventDispatcher(r -> {
            throw new IllegalStateException("unknown outcome");
        }, plugins, mock(Logger.class), recovery, counts);
        dispatcher.accept(request);
        verify(recovery).markPending(player.getUniqueId(), 10, "PROCESSING");
        verify(recovery, never()).resolve(any(), anyInt());
        verify(player).sendMessage(contains("決済の結果が不明"));
    }

    @Test void reportsExecutionErrorsToThePlayerAndTheLog() throws Exception {
        Logger logger = mock(Logger.class);
        var dispatcher = new TradeEventDispatcher(r -> {
            throw new SQLException("db");
        }, plugins, logger, recovery, counts);

        dispatcher.accept(request);

        verify(player).sendMessage(contains("エラー"));
        verify(logger).log(any(), contains("EXECUTION_ERROR"), any(SQLException.class));
        // A plain SQLException is a definite (rolled-back) failure, so the write-ahead row is released.
        verify(recovery).resolve(player.getUniqueId(), 10);
    }

    @Test void recordsPendingBeforeExecutingAndResolvesItOnSuccess() throws Exception {
        var processor = mock(TradeEventDispatcher.Processor.class);
        when(processor.execute(any())).thenReturn(Result.SUCCESS);
        var dispatcher = new TradeEventDispatcher(processor, plugins, mock(Logger.class), recovery, counts);

        dispatcher.accept(request);

        var order = inOrder(recovery, processor);
        order.verify(recovery).markPending(player.getUniqueId(), 10, "PROCESSING");
        order.verify(processor).execute(request);
        order.verify(recovery).resolve(player.getUniqueId(), 10);
        verify(player).sendMessage(contains("取引が成立"));
    }

    @Test void resolvesPendingOnAClearReturnedFailure() throws Exception {
        var dispatcher = new TradeEventDispatcher(r -> Result.INSUFFICIENT_BALANCE,
                plugins, mock(Logger.class), recovery, counts);

        dispatcher.accept(request);

        verify(recovery).markPending(player.getUniqueId(), 10, "PROCESSING");
        verify(recovery).resolve(player.getUniqueId(), 10);
        verify(player).sendMessage(contains("残高が不足"));
    }

    @Test void recordsAnUncertainPaymentAsPendingBeforeExecuting() throws Exception {
        var dispatcher = new TradeEventDispatcher(r -> {
            throw new BalanceRepository.SettlementUncertainException(new SQLException("lost"));
        }, plugins, mock(Logger.class), recovery, counts);

        dispatcher.accept(request);

        verify(recovery).markPending(player.getUniqueId(), 10, "PROCESSING");
        // The store may already be closed; the write-ahead row must stand and no new write is attempted.
        verify(recovery, never()).resolve(any(), anyInt());
        verify(recovery, times(1)).markPending(any(), anyInt(), anyString());
        verify(player).sendMessage(contains("決済の結果が不明"));
    }

    @Test void keepsPendingOnAnUncertainDelivery() throws Exception {
        var processor = mock(TradeEventDispatcher.Processor.class);
        when(processor.execute(any())).thenThrow(mock(TradeService.DeliveryException.class));
        var dispatcher = new TradeEventDispatcher(processor, plugins, mock(Logger.class), recovery, counts);

        dispatcher.accept(request);

        verify(recovery).markPending(player.getUniqueId(), 10, "PROCESSING");
        verify(recovery).markPending(player.getUniqueId(), 10, "DELIVERY_UNCERTAIN");
        verify(recovery, never()).resolve(any(), anyInt());
        verify(player).sendMessage(contains("報酬の受け渡しが不明"));
    }

    @Test void doesNotExecuteWhenTheWriteAheadRecordFails() throws Exception {
        doThrow(new SQLException("closed")).when(recovery).markPending(any(), anyInt(), anyString());
        var processor = mock(TradeEventDispatcher.Processor.class);
        var dispatcher = new TradeEventDispatcher(processor, plugins, mock(Logger.class), recovery, counts);

        dispatcher.accept(request);

        verifyNoInteractions(processor);
        verify(recovery, never()).resolve(any(), anyInt());
        verify(player).sendMessage(contains("エラー"));
    }

    @Test void refusesARetryWhileAnOutcomeIsPending() throws Exception {
        when(recovery.isPending(player.getUniqueId(), 10)).thenReturn(true);
        var processor = mock(TradeEventDispatcher.Processor.class);
        var dispatcher = new TradeEventDispatcher(processor, plugins, mock(Logger.class), recovery, counts);

        dispatcher.accept(request);

        verifyNoInteractions(processor);
        verify(player).sendMessage(contains("保留中"));
        verify(plugins).callEvent(any());
    }

    @Test void returnsTheOutcomeForCallersThatReactToIt() {
        var dispatcher = new TradeEventDispatcher(r -> Result.INSUFFICIENT_BALANCE,
                plugins, mock(Logger.class), recovery, counts);

        assertEquals(Result.INSUFFICIENT_BALANCE, dispatcher.run(request));
        verify(player).sendMessage(contains("残高が不足"));
    }

    @Test void mapsEveryResultToAMessage() {
        for (Result result : Result.values()) {
            assertNotNull(TradeEventDispatcher.message(result));
            assertFalse(TradeEventDispatcher.message(result).isBlank());
        }
    }
}
