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

    @Test void readingPageTwoDoesNotReloadAgain() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        var names = java.util.stream.IntStream.rangeClosed(1, 11).mapToObj(i -> "NPC" + i).toList();
        when(refresh.refresh(directory, directory, "hocon")).thenReturn(new RefreshResult(11, 0, 0, 0, names));
        var cmd = command();
        cmd.onCommand(sender, null, "npcupdate", new String[0]);
        cmd.onCommand(sender, null, "npcupdate", new String[]{"2"});
        verify(refresh, times(1)).refresh(directory, directory, "hocon");
        verify(sender).sendMessage("§7- §fNPC11");
    }

    @Test void showsResultOnSeparateLinesWithCounts() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(refresh.refresh(directory, directory, "hocon"))
                .thenReturn(new RefreshResult(3, 1, 2, 4, List.of("駅員", "商人")));

        assertTrue(command().onCommand(sender, null, "npcupdate", new String[0]));

        var messages = ArgumentCaptor.forClass(String.class);
        verify(sender, times(8)).sendMessage(messages.capture());
        assertEquals(List.of(
                "§a=== NPC 更新 ===",
                "§7- 成功: §a3件", "§7- 失敗: §c1件", "§7- 消失: §e2件", "§7- ファイル不正: §c4件",
                "§e## NPC名", "§7- §f駅員", "§7- §f商人"), messages.getAllValues());
    }

    @Test void omitsTheIdLineWhenNothingWasApplied() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(refresh.refresh(directory, directory, "hocon"))
                .thenReturn(new RefreshResult(0, 0, 0, 1, List.of()));

        command().onCommand(sender, null, "npcupdate", new String[0]);

        var messages = ArgumentCaptor.forClass(String.class);
        verify(sender, times(5)).sendMessage(messages.capture());
        assertEquals(List.of(
                "§a=== NPC 更新 ===",
                "§7- 成功: §a0件", "§7- 失敗: §c0件", "§7- 消失: §e0件", "§7- ファイル不正: §c1件"), messages.getAllValues());
    }

    @Test void requiresPermission() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(false);

        command().onCommand(sender, null, "npcupdate", new String[0]);

        verifyNoInteractions(refresh);
        verify(sender).sendMessage("§c[エラー] §f権限がありません。");
    }
}
