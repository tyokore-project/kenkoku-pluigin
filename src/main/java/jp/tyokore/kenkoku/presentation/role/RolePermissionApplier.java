package jp.tyokore.kenkoku.presentation.role;

import java.sql.SQLException;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.application.role.RoleService;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.Plugin;

/**
 * Applies assigned roles' permissions via a single PermissionAttachment per
 * player. Re-applying always removes the old attachment first, so a
 * permission is never granted twice. LuckPerms integration is out of scope.
 */
public final class RolePermissionApplier implements Listener {
    private final Plugin plugin;
    private final RoleService service;
    private final boolean enabled;
    private final Logger logger;
    private final Map<UUID, PermissionAttachment> attachments = new HashMap<>();
    private final Map<UUID, Player> players = new HashMap<>();

    public RolePermissionApplier(Plugin plugin, RoleService service, boolean enabled, Logger logger) {
        this.plugin = java.util.Objects.requireNonNull(plugin);
        this.service = java.util.Objects.requireNonNull(service);
        this.enabled = enabled;
        this.logger = logger != null ? logger : Logger.getLogger(RolePermissionApplier.class.getName());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        apply(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        detach(event.getPlayer());
    }

    /** Fetches roles first: on a read failure the existing attachment stays and {@code false} is returned. */
    public boolean apply(Player player) {
        if (!enabled) return true;
        java.util.Set<String> permissions;
        try {
            permissions = service.permissionsOf(player.getUniqueId());
        } catch (SQLException e) {
            logger.log(Level.SEVERE, "Failed to read roles for permission application", e);
            return false;
        }
        detach(player);
        if (permissions.isEmpty()) return true;
        var attachment = player.addAttachment(plugin);
        attachments.put(player.getUniqueId(), attachment);
        players.put(player.getUniqueId(), player);
        for (String permission : permissions) attachment.setPermission(permission, true);
        return true;
    }

    public void detach(Player player) {
        players.remove(player.getUniqueId());
        var attachment = attachments.remove(player.getUniqueId());
        if (attachment != null) player.removeAttachment(attachment);
    }

    /** Releases every held attachment (plugin disable / reload while players stay online). */
    public void detachAll() {
        var held = new HashMap<>(attachments);
        var owners = new HashMap<>(players);
        attachments.clear();
        players.clear();
        for (var entry : held.entrySet()) {
            var player = owners.get(entry.getKey());
            if (player != null) player.removeAttachment(entry.getValue());
        }
    }

    public void refreshAll(Collection<Player> players) {
        if (!enabled) return;
        for (Player player : players) apply(player);
    }
}
