package jp.tyokore.kenkoku.infrastructure.storage;

import java.sql.Connection;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.application.trade.TradeRequest;
import jp.tyokore.kenkoku.application.trade.TradeService.Result;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.trade.TradeExecutionCounts;
import jp.tyokore.kenkoku.infrastructure.trade.TradeRecovery;
import jp.tyokore.kenkoku.presentation.trade.TradeEventDispatcher;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.JDBC;
import static jp.tyokore.kenkoku.infrastructure.storage.SqlDialect.SQLITE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.Mockito.*;

/**
 * A settlement whose commit persists but whose acknowledgement is lost closes the store, so a
 * pending row written afterwards could never be saved. The write-ahead row must survive a restart
 * and block any second settlement of the same player and trade.
 */
class SettlementRecoveryIntegrationTest {
    @TempDir java.nio.file.Path directory;

    @Test void anUncertainCommitStaysPendingAcrossARestartAndBlocksASettlementRetry() throws Exception {
        var playerId = UUID.randomUUID();
        var player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(playerId);
        var plugins = mock(PluginManager.class);
        var request = new TradeRequest(player, UUID.randomUUID(), 1, 7);

        Connection actual = new JDBC().connect("jdbc:sqlite:" + directory.resolve("kenkoku.db"), new Properties());
        Connection boundary = mock(Connection.class, delegatesTo(actual));
        var failCommit = new AtomicBoolean(false);
        doAnswer(call -> {
            actual.commit();
            if (failCommit.get()) throw new java.sql.SQLException("commit acknowledgement lost");
            return null;
        }).when(boundary).commit();

        try (var store = new JdbcStore(boundary, SQLITE)) {
            var balances = new BalanceRepository(store);
            balances.set(playerId, 100);
            var recovery = new TradeRecovery(store);
            var processor = mock(TradeEventDispatcher.Processor.class);
            when(processor.execute(any())).thenAnswer(call -> switch (balances.settleQuest(playerId, 7, 5, 10, 0)) {
                case SETTLED -> Result.SUCCESS;
                case BALANCE_REJECTED -> Result.BALANCE_REJECTED;
                case LIMIT_REACHED -> Result.QUEST_LIMIT_REACHED;
            });
            var dispatcher = new TradeEventDispatcher(processor, plugins, mock(Logger.class), recovery, new TradeExecutionCounts(store));

            failCommit.set(true);
            dispatcher.accept(request);

            verify(player).sendMessage(contains("決済の結果が不明"));
            // The failed commit closed the store; nothing may be written through it any more.
            assertThrows(java.sql.SQLException.class, () -> store.execute(connection -> 1));
        }

        try (var reopened = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(reopened);
            var recovery = new TradeRecovery(reopened);
            // The commit did persist, exactly once.
            assertEquals(90, balances.get(playerId));
            assertEquals(1, balances.questCount(playerId, 7));
            // The write-ahead row survived the restart, even though the store was closed at failure time.
            assertTrue(recovery.isPending(playerId, 7), "uncertain settlement must stay pending across a restart");

            var processor = mock(TradeEventDispatcher.Processor.class);
            var dispatcher = new TradeEventDispatcher(processor, plugins, mock(Logger.class), recovery, new TradeExecutionCounts(reopened));
            dispatcher.accept(request);

            verifyNoInteractions(processor);
            verify(player).sendMessage(contains("保留中"));
            assertEquals(90, balances.get(playerId));
            assertEquals(1, balances.questCount(playerId, 7));
        }
    }
}
