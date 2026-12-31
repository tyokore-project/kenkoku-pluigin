package jp.tyokore.kenkoku.presentation.npc;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent.Status;
import org.junit.jupiter.api.Test;

class NpcDialogTest {
    @Test void onlySuccessfulLoadingOfOurPackDecoratesTheCurrentPlayer() {
        var player = mock(Player.class);
        var other = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(other.getUniqueId()).thenReturn(UUID.randomUUID());
        var dialog = new NpcDialog(null);
        var event = mock(PlayerResourcePackStatusEvent.class);
        when(event.getPlayer()).thenReturn(player);
        when(event.getStatus()).thenReturn(Status.SUCCESSFULLY_LOADED);
        when(event.getID()).thenReturn(UUID.randomUUID());
        dialog.pack(event);
        assertFalse(dialog.decorated(player));
        when(event.getID()).thenReturn(NpcDialog.PACK);
        for (var status : Status.values()) {
            when(event.getStatus()).thenReturn(status);
            dialog.pack(event);
            assertEquals(status == Status.SUCCESSFULLY_LOADED, dialog.decorated(player));
            assertFalse(dialog.decorated(other));
        }
        when(event.getStatus()).thenReturn(Status.SUCCESSFULLY_LOADED);
        dialog.pack(event);
        var quit = mock(PlayerQuitEvent.class);
        when(quit.getPlayer()).thenReturn(player);
        dialog.quit(quit);
        assertFalse(dialog.decorated(player));
    }

    @Test void compactItemsFitSixColumnsAndLongPricesExpand() {
        var compact = new NpcDialog.Entry("石24 1 G", () -> {});
        var longName = new NpcDialog.Entry("表示幅確認用の長い名前の石材 1,234,567,890 G", () -> {});
        assertEquals(6, NpcDialog.columns(List.of(compact), 6));
        assertEquals(1, NpcDialog.columns(List.of(compact, longName), 6));
    }

    @Test void pageBoundaries() {
        for (int limit : List.of(5, 24)) {
            for (int size : List.of(0, 1, limit)) assertEquals(1, NpcDialog.pages(size, limit));
            assertEquals(2, NpcDialog.pages(limit+1, limit));
            var rows = new ArrayList<NpcDialog.Entry>();
            var pages = new ArrayList<Integer>();
            NpcDialog.navigation(rows, 0, 2, pages::add);
            NpcDialog.navigation(rows, 1, 2, pages::add);
            rows.forEach(row -> row.action().run());
            assertEquals(List.of(1,0), pages);
        }
    }

    @Test void oldClosedInvalidAndDisconnectedActionsCannotExecute() {
        var player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.isOnline()).thenReturn(true);
        var dialog = new NpcDialog(null);
        var action = mock(Runnable.class);
        var rows = List.of(new NpcDialog.Entry("購入", action));
        var old = dialog.session(player, rows);
        var current = dialog.session(player, rows);
        old.accept(0);
        current.accept(-1);
        current.accept(0);
        dialog.session(player, rows).accept(1);
        var stale = dialog.session(player, rows);
        var quit = mock(PlayerQuitEvent.class);
        when(quit.getPlayer()).thenReturn(player);
        dialog.quit(quit);
        stale.accept(0);
        verifyNoInteractions(action);
        var live = dialog.session(player, rows);
        live.accept(0);
        live.accept(0);
        verify(action).run();
    }
}
