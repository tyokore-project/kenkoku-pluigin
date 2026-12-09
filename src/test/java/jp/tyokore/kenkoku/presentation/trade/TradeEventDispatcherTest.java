package jp.tyokore.kenkoku.presentation.trade;

import java.sql.SQLException;
import java.util.UUID;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.application.trade.TradeRequest;
import jp.tyokore.kenkoku.application.trade.TradeService.Result;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TradeEventDispatcherTest {
    private final Player player = mock(Player.class);
    private final PluginManager plugins = mock(PluginManager.class);
    private final TradeRequest request = new TradeRequest(player, UUID.randomUUID(), 1, 10);

    @Test void tellsThePlayerWhyTheTradeFailed() {
        var dispatcher = new TradeEventDispatcher(r -> Result.QUEST_LIMIT_REACHED, plugins, mock(Logger.class));

        dispatcher.accept(request);

        verify(player).sendMessage(contains("回数上限"));
        verify(plugins).callEvent(any());
    }

    @Test void reportsExecutionErrorsToThePlayerAndTheLog() throws Exception {
        Logger logger = mock(Logger.class);
        var dispatcher = new TradeEventDispatcher(r -> {
            throw new SQLException("db");
        }, plugins, logger);

        dispatcher.accept(request);

        verify(player).sendMessage(contains("エラー"));
        verify(logger).log(any(), contains("EXECUTION_ERROR"), any(SQLException.class));
    }

    @Test void mapsEveryResultToAMessage() {
        for (Result result : Result.values()) {
            assertNotNull(TradeEventDispatcher.message(result));
            assertFalse(TradeEventDispatcher.message(result).isBlank());
        }
    }
}
