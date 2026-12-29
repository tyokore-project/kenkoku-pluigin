package jp.tyokore.kenkoku.presentation.currency;

import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;

import java.nio.file.Path;
import java.util.UUID;
import java.util.logging.Logger;
import java.util.logging.Level;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerJoinEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PlayerBalanceListenerTest {
    @TempDir Path directory;

    @Test void firstJoinStartsAtZeroAndRejoinPreservesBalance() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            var listener = new PlayerBalanceListener(balances, mock(Logger.class));
            Player player = mock(Player.class);
            when(player.getUniqueId()).thenReturn(UUID.randomUUID());
            var event = mock(PlayerJoinEvent.class);
            when(event.getPlayer()).thenReturn(player);
            listener.onJoin(event);
            assertEquals(0, balances.get(player.getUniqueId()));
            balances.set(player.getUniqueId(), 55);
            listener.onJoin(event);
            assertEquals(55, balances.get(player.getUniqueId()));
            Logger logger = mock(Logger.class);
            store.close();
            new PlayerBalanceListener(balances, logger).onJoin(event);
            verify(logger).log(eq(Level.SEVERE), anyString(), any(Throwable.class));
            verify(player).sendMessage("§c[エラー] §f残高を読み込めませんでした。運営に連絡してください。");
        }
    }
}
