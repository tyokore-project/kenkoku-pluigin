package jp.tyokore.kenkoku.presentation.point;

import java.util.List;
import jp.tyokore.kenkoku.application.point.PointListService;
import jp.tyokore.kenkoku.application.point.PointListService.Entry;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PointListCommandTest {
    private final PointListService service = mock(PointListService.class);
    private final Player player = mock(Player.class);
    private final PointListCommand command = new PointListCommand(service);

    @Test void listsNearbyPointsInTheUnifiedFormat() throws Exception {
        when(service.list(player, 50)).thenReturn(List.of(
                new Entry(1, "spawn", 3, 64, 4, 103),
                new Entry(2, "shop", -7, 70, 8, 120)));

        assertTrue(command.onCommand(player, null, "ptlist", new String[0]));

        verify(player).sendMessage("§a=== 近くのポイント ===");
        verify(player).sendMessage("§7[1] spawn: §a(3, 64, 4) §7料金: §a103");
        verify(player).sendMessage("§7[2] shop: §a(-7, 70, 8) §7料金: §a120");
    }

    @Test void usesTheGivenRadiusAndReportsNoPoints() throws Exception {
        when(service.list(player, 10)).thenReturn(List.of());

        assertTrue(command.onCommand(player, null, "ptlist", new String[] {"10"}));

        verify(service).list(player, 10);
        verify(player).sendMessage("§a=== 近くのポイント ===");
        verify(player).sendMessage("§7ポイント: §aなし");
    }

    @Test void rejectsNonPlayersAndBadRadius() throws Exception {
        var console = mock(CommandSender.class);

        assertTrue(command.onCommand(console, null, "ptlist", new String[0]));
        verify(console).sendMessage("§cプレイヤーのみ実行できます");

        assertTrue(command.onCommand(player, null, "ptlist", new String[] {"abc"}));
        verify(player).sendMessage("§c使い方: /ptlist [半径]");
        verifyNoInteractions(service);
    }
}
