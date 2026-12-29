package jp.tyokore.kenkoku.presentation.treasury;

import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.infrastructure.organization.CasteRepository;
import jp.tyokore.kenkoku.infrastructure.treasury.Treasury;
import jp.tyokore.kenkoku.infrastructure.treasury.Treasury.Action;
import jp.tyokore.kenkoku.infrastructure.treasury.Treasury.Entry;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TreasuryFareHistoryTest {
    @Test void historyShowsFareAsItsOwnIncomeLabel() throws Exception {
        var treasury = mock(Treasury.class);
        var memberships = mock(CasteRepository.class);
        var command = new TreasuryCommand(treasury, memberships, mock(Logger.class));
        var player = mock(Player.class);
        var actor = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(actor);
        when(player.getName()).thenReturn("Alice");
        when(memberships.targets(actor)).thenReturn(List.of(new CasteRepository.Target("1", "青空国", true)));
        when(treasury.history(actor, "1")).thenReturn(List.of(new Entry("1", "G", actor, 0, 50, Action.FARE)));
        try (var bukkit = mockStatic(org.bukkit.Bukkit.class)) {
            bukkit.when(() -> org.bukkit.Bukkit.getPlayer(actor)).thenReturn(player);
            assertTrue(command.onCommand(player, null, "treasury", new String[]{"history", "青空国"}));
        }
        verify(player).sendMessage("§6国庫 青空国 の履歴（直近10件まで・日本時間）");
        verify(player).sendMessage("§7- 1970/01/01 09:00:00 運賃 50 G Alice");
        verify(player, never()).sendMessage(contains("[エラー]"));
    }
}
