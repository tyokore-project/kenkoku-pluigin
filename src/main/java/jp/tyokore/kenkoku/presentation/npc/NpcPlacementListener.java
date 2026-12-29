package jp.tyokore.kenkoku.presentation.npc;

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import java.sql.SQLException;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.infrastructure.npc.NpcPlacementRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcPlacementRepository.Placement;
import jp.tyokore.kenkoku.infrastructure.npc.NpcSpawner;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.entity.EntityTeleportEvent;

/** Keeps the placement record in step with NPC spawns, moves and removals. */
public final class NpcPlacementListener implements Listener {
    private final NpcPlacementRepository placements;
    private final Logger logger;

    public NpcPlacementListener(NpcPlacementRepository placements, Logger logger) {
        this.placements = placements;
        this.logger = logger;
    }

    @EventHandler(ignoreCancelled = true)
    public void onAdd(EntityAddToWorldEvent event) {
        record(event.getEntity());
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(EntityTeleportEvent event) {
        record(event.getEntity());
    }

    @EventHandler
    public void onRemove(EntityRemoveEvent event) {
        Entity entity = event.getEntity();
        if (!NpcSpawner.isManaged(entity)) return;
        try {
            placements.remove(entity.getUniqueId());
        } catch (SQLException e) {
            logger.log(Level.SEVERE, "Failed to remove NPC placement", e);
        }
    }

    private void record(Entity entity) {
        Integer npcId = NpcSpawner.definitionId(entity);
        if (npcId == null) return;
        Location location = entity.getLocation();
        try {
            placements.record(new Placement(npcId, entity.getUniqueId(), location.getWorld().getName(),
                    location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch()));
        } catch (SQLException e) {
            logger.log(Level.SEVERE, "Failed to record NPC placement", e);
        }
    }
}
