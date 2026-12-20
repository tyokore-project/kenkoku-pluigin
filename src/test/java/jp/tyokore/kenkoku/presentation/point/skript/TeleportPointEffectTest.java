package jp.tyokore.kenkoku.presentation.point.skript;

import java.sql.SQLException;
import jp.tyokore.kenkoku.application.point.PointListService;
import jp.tyokore.kenkoku.application.point.TeleportService;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TeleportPointEffectTest {
    private final PointListService service = mock(PointListService.class);
    private final Player player = mock(Player.class);

    @Test void reportsSuccessRejectionAndErrors() throws Exception {
        when(service.select(player, 1))
                .thenReturn(new PointListService.Selection(TeleportService.Result.TELEPORTED, 100));
        when(service.select(player, 2))
                .thenReturn(new PointListService.Selection(TeleportService.Result.INSUFFICIENT_BALANCE, 100));
        when(service.select(player, 3)).thenThrow(new IllegalArgumentException("gone"));
        when(service.select(player, 4)).thenThrow(new SQLException("db"));

        assertEquals("TELEPORTED", TeleportPointEffect.teleport(service, player, 1));
        assertEquals("INSUFFICIENT_BALANCE", TeleportPointEffect.teleport(service, player, 2));
        assertEquals("ERROR", TeleportPointEffect.teleport(service, player, 3));
        assertEquals("ERROR", TeleportPointEffect.teleport(service, player, 4));
    }
}
