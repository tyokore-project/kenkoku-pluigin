package jp.tyokore.kenkoku.presentation.treasury;

import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.infrastructure.organization.CasteRepository;
import jp.tyokore.kenkoku.infrastructure.treasury.Treasury.Action;
import jp.tyokore.kenkoku.infrastructure.treasury.Treasury.Entry;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TreasuryReserveHistoryTest {
    @Test void commandShowsReserveDirectionsInHistory() throws Exception {
        var treasury = mock(jp.tyokore.kenkoku.infrastructure.treasury.Treasury.class);
        var memberships = mock(CasteRepository.class);
        var command = new TreasuryCommand(treasury, memberships, mock(Logger.class));
        var player = mock(Player.class);
        var actor = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(actor);
        when(player.getName()).thenReturn("Alice");
        when(memberships.targets(actor)).thenReturn(List.of(new CasteRepository.Target("1", "青空国", true)));
        when(treasury.history(actor, "1")).thenReturn(List.of(
                new Entry("1", "G", actor, 0, 60, Action.RES_DEP),
                new Entry("1", "G", actor, 0, 30, Action.RES_WD)));
        try (var bukkit = mockStatic(org.bukkit.Bukkit.class)) {
            bukkit.when(() -> org.bukkit.Bukkit.getPlayer(actor)).thenReturn(player);
            assertTrue(command.onCommand(player, null, "treasury", new String[]{"history", "青空国"}));
        }
        verify(player).sendMessage("§7- 1970/01/01 09:00:00 準備金預入 60 G Alice");
        verify(player).sendMessage("§7- 1970/01/01 09:00:00 準備金引出 30 G Alice");
        verify(player, never()).sendMessage(contains("[エラー]"));
    }
}
