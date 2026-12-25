package jp.tyokore.kenkoku.presentation.npc;

import java.nio.file.Path;
import java.util.List;
import jp.tyokore.kenkoku.application.npc.NpcRefreshService;
import jp.tyokore.kenkoku.application.npc.NpcRefreshService.RefreshResult;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NpcUpdateCommandTest {
    private final NpcRefreshService refresh = mock(NpcRefreshService.class);
    private final CommandSender sender = mock(CommandSender.class);
    private final Path directory = Path.of(".");

    private NpcUpdateCommand command() {
        return new NpcUpdateCommand(refresh, directory, directory, "hocon");
    }

    @Test void showsResultOnSeparateLinesWithCounts() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(refresh.refresh(directory, directory, "hocon"))
                .thenReturn(new RefreshResult(3, 1, 2, 4, List.of("駅員", "商人")));

        assertTrue(command().onCommand(sender, null, "npcupdate", new String[0]));

        var messages = ArgumentCaptor.forClass(String.class);
        verify(sender, times(3)).sendMessage(messages.capture());
        assertEquals(List.of(
                "§a=== NPC 更新 ===",
                "§7成功: §a3件 §7失敗: §c1件 §7消失: §e2件 §7ファイル不正: §c4件",
                "§7NPC名: §a駅員, 商人"), messages.getAllValues());
    }

    @Test void omitsTheIdLineWhenNothingWasApplied() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(refresh.refresh(directory, directory, "hocon"))
                .thenReturn(new RefreshResult(0, 0, 0, 1, List.of()));

        command().onCommand(sender, null, "npcupdate", new String[0]);

        var messages = ArgumentCaptor.forClass(String.class);
        verify(sender, times(2)).sendMessage(messages.capture());
        assertEquals(List.of(
                "§a=== NPC 更新 ===",
                "§7成功: §a0件 §7失敗: §c0件 §7消失: §e0件 §7ファイル不正: §c1件"), messages.getAllValues());
    }

    @Test void requiresPermission() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(false);

        command().onCommand(sender, null, "npcupdate", new String[0]);

        verifyNoInteractions(refresh);
        verify(sender).sendMessage("§c権限がありません。");
    }
}
