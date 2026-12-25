package jp.tyokore.kenkoku.presentation.npc;

import java.nio.file.Path;
import java.util.List;
import jp.tyokore.kenkoku.application.npc.NpcRefreshService;
import jp.tyokore.kenkoku.application.npc.NpcReloadService;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class KUpdateCommandTest {
    @TempDir Path directory;

    private final NpcRefreshService refresh = mock(NpcRefreshService.class);
    private final NpcReloadService reload = mock(NpcReloadService.class);
    private final CommandSender sender = mock(CommandSender.class);

    private KUpdateCommand command() {
        return new KUpdateCommand(refresh, reload, directory, directory, directory, "hocon", directory, () -> true);
    }

    @Test void showsResultOnSeparateLinesWithCountsAndSymbols() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(reload.reloadItems(directory, "hocon")).thenReturn(new NpcReloadService.ReloadResult(
                List.of(1, 2), List.of(new NpcReloadService.Failure("bad.conf", "invalid"))));
        when(refresh.refresh(directory, directory, "hocon"))
                .thenReturn(new NpcRefreshService.RefreshResult(3, 1, 2, 4, List.of("駅員", "商人")));

        assertTrue(command().onCommand(sender, null, "kupdate", new String[0]));

        var messages = ArgumentCaptor.forClass(String.class);
        verify(sender, times(6)).sendMessage(messages.capture());
        assertEquals(List.of(
                "§a=== 更新結果 ===",
                "§7アイテム: §a成功 2件 §c不正 1件",
                "§7システムアイテム: §a再読み込みしました",
                "§7役職: §a再読み込みしました",
                "§7NPC: §a成功 3件 §c失敗 1件 §e消失 2件 §cファイル不正 4件",
                "§7NPC名: §a駅員, 商人"), messages.getAllValues());
    }

    @Test void omitsTheAppliedIdLineWhenNoIdsWereApplied() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(reload.reloadItems(directory, "hocon"))
                .thenReturn(new NpcReloadService.ReloadResult(List.of(), List.of()));
        when(refresh.refresh(directory, directory, "hocon"))
                .thenReturn(new NpcRefreshService.RefreshResult(0, 0, 0, 1, List.of()));

        assertTrue(command().onCommand(sender, null, "kupdate", new String[0]));

        var messages = ArgumentCaptor.forClass(String.class);
        verify(sender, times(5)).sendMessage(messages.capture());
        assertEquals(List.of(
                "§a=== 更新結果 ===",
                "§7アイテム: §a成功 0件 §c不正 0件",
                "§7システムアイテム: §a再読み込みしました",
                "§7役職: §a再読み込みしました",
                "§7NPC: §a成功 0件 §c失敗 0件 §e消失 0件 §cファイル不正 1件"), messages.getAllValues());
    }

    @Test void reportsAFailedRoleReload() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(reload.reloadItems(directory, "hocon")).thenReturn(new NpcReloadService.ReloadResult(List.of(), List.of()));
        when(refresh.refresh(directory, directory, "hocon"))
                .thenReturn(new NpcRefreshService.RefreshResult(0, 0, 0, 0, List.of()));
        var command = new KUpdateCommand(refresh, reload, directory, directory, directory, "hocon", directory,
                () -> false);

        command.onCommand(sender, null, "kupdate", new String[0]);

        verify(sender).sendMessage("§c役職: 再読み込みに失敗しました");
    }
}
