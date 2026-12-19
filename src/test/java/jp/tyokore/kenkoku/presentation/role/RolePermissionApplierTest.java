package jp.tyokore.kenkoku.presentation.role;

import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.application.role.RoleService;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RolePermissionApplierTest {
    private final Plugin plugin = mock(Plugin.class);
    private final RoleService service = mock(RoleService.class);
    private final Logger logger = mock(Logger.class);
    private final UUID id = UUID.randomUUID();

    private Player player(PermissionAttachment attachment) {
        var player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(id);
        when(player.addAttachment(plugin)).thenReturn(attachment);
        return player;
    }

    @Test void joinAppliesPermissionsQuitReleasesAndReapplyRemovesOldAttachment() throws Exception {
        var first = mock(PermissionAttachment.class);
        var second = mock(PermissionAttachment.class);
        var player = player(first);
        when(player.addAttachment(plugin)).thenReturn(first, second);
        when(service.permissionsOf(id)).thenReturn(Set.of("kenkoku.role.king"));

        var applier = new RolePermissionApplier(plugin, service, true, logger);
        var join = mock(PlayerJoinEvent.class);
        when(join.getPlayer()).thenReturn(player);
        applier.onJoin(join);
        verify(first).setPermission("kenkoku.role.king", true);

        applier.apply(player);
        verify(player).removeAttachment(first);
        verify(second).setPermission("kenkoku.role.king", true);

        var quit = mock(PlayerQuitEvent.class);
        when(quit.getPlayer()).thenReturn(player);
        applier.onQuit(quit);
        verify(player).removeAttachment(second);

        applier.onQuit(quit);
        verify(player, times(2)).removeAttachment(any());
    }

    @Test void readFailureKeepsExistingAttachmentAndReturnsFalse() throws Exception {
        var first = mock(PermissionAttachment.class);
        var player = player(first);
        var applier = new RolePermissionApplier(plugin, service, true, logger);
        when(service.permissionsOf(id)).thenReturn(Set.of("kenkoku.role.king"));
        assertTrue(applier.apply(player));
        when(service.permissionsOf(id)).thenThrow(new java.sql.SQLException("down"));
        assertFalse(applier.apply(player));
        verify(player, never()).removeAttachment(first);
        verify(player, never()).removeAttachment(any());
    }

    @Test void detachAllReleasesEveryAttachment() throws Exception {
        var first = mock(PermissionAttachment.class);
        var player = player(first);
        when(service.permissionsOf(id)).thenReturn(Set.of("kenkoku.role.king"));
        var applier = new RolePermissionApplier(plugin, service, true, logger);
        applier.apply(player);
        applier.detachAll();
        verify(player).removeAttachment(first);
        applier.detachAll();
        verify(player, times(1)).removeAttachment(any());
    }

    @Test void disabledApplierDoesNothing() throws Exception {
        var player = player(mock(PermissionAttachment.class));
        var applier = new RolePermissionApplier(plugin, service, false, logger);
        applier.apply(player);
        var join = mock(PlayerJoinEvent.class);
        when(join.getPlayer()).thenReturn(player);
        applier.onJoin(join);
        verifyNoInteractions(service);
        verify(player, never()).addAttachment(any(Plugin.class));
    }

    @Test void noPermissionsCreatesNoAttachment() throws Exception {
        var player = player(mock(PermissionAttachment.class));
        when(service.permissionsOf(id)).thenReturn(Set.of());
        var applier = new RolePermissionApplier(plugin, service, true, logger);
        applier.apply(player);
        verify(player, never()).addAttachment(any(Plugin.class));
    }
}
