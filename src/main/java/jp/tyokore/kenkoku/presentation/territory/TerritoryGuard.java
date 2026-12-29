package jp.tyokore.kenkoku.presentation.territory;

import java.sql.SQLException;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import jp.tyokore.kenkoku.infrastructure.territory.Territories;
import jp.tyokore.kenkoku.infrastructure.territory.Territories.Plot;
import jp.tyokore.kenkoku.infrastructure.territory.Territories.Owner;

/**
 * Guards territory placement and movement. Cancels unauthorized block actions
 * and shows territorial titles on chunk boundary crossings.
 */
public final class TerritoryGuard implements Listener {

    private final Territories lands;
    private final Logger logger;

    public TerritoryGuard(Territories lands, Logger logger) {
        this.lands = lands;
        this.logger = logger;
    }

    static Plot plotAt(Location location) {
        World world = location.getWorld();
        return new Plot(world.getName(), world.getKey().toString(),
                location.getBlockX() >> 4, location.getBlockZ() >> 4);
    }

    private boolean allowed(UUID actor, Location location) {
        try {
            return lands.canBuild(actor, plotAt(location));
        } catch (SQLException | IllegalArgumentException e) {
            logger.log(java.util.logging.Level.SEVERE, "Cannot verify territory access", e);
            return false;
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        var actor = event.getPlayer().getUniqueId();
        if (!allowed(actor, event.getBlockPlaced().getLocation())) event.setCancelled(true);
        if (event instanceof org.bukkit.event.block.BlockMultiPlaceEvent multi) {
            for (var block : multi.getReplacedBlockStates()) {
                if (!allowed(actor, block.getLocation())) {
                    event.setCancelled(true);
                    return;
                }
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (!allowed(event.getPlayer().getUniqueId(), event.getBlock().getLocation())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        if (!allowed(event.getPlayer().getUniqueId(), event.getBlock().getLocation())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        if (!allowed(event.getPlayer().getUniqueId(), event.getBlock().getLocation())) event.setCancelled(true);
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        var from = event.getFrom();
        var to = event.getTo();
        if (to == null || (from.getWorld() == to.getWorld() && from.getBlockX() >> 4 == to.getBlockX() >> 4
                && from.getBlockZ() >> 4 == to.getBlockZ() >> 4)) return;
        try {
            var owner = lands.owner(plotAt(to));
            if (!owner.equals(lands.owner(plotAt(from)))) {
                event.getPlayer().showTitle(net.kyori.adventure.title.Title.title(
                        net.kyori.adventure.text.Component.text(owner.map(Owner::name).orElse("未取得地")),
                        net.kyori.adventure.text.Component.empty()));
            }
        } catch (SQLException | IllegalArgumentException e) {
            logger.log(java.util.logging.Level.WARNING, "Cannot resolve territory title", e);
        }
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        onPlayerMove(event);
    }
}
