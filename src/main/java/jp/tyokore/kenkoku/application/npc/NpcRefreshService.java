package jp.tyokore.kenkoku.application.npc;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import java.nio.file.Path;
import jp.tyokore.kenkoku.domain.npc.NpcDefinition;
import jp.tyokore.kenkoku.infrastructure.npc.NpcAppearance;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcPlacementRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcRefreshLoader;
import jp.tyokore.kenkoku.infrastructure.npc.NpcSpawner;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.Merchant;
import org.bukkit.inventory.MerchantInventory;

/**
 * Marks the managed NPCs that exist at selection time, so a later replacement
 * removes exactly those and never normal villagers or NPCs spawned afterwards.
 */
public final class NpcRefreshService {
    public static final String OLD_TAG = "kenkoku_npc_old";

    /**
     * Counts of one update run and the NPC names applied from the files.
     * Files rejected during the reload are reported separately.
     */
    public record RefreshResult(int updated, int failed, int missing, int rejectedFiles, List<String> applied) {
        public RefreshResult {
            applied = List.copyOf(applied);
        }
    }

    private final NpcDefinitionRepository definitions;
    private final NpcSpawner spawner;
    private final NpcPlacementRepository placements;
    private final NpcRefreshLoader loader;
    private final NpcReloadService reloader;
    private final Supplier<List<? extends Player>> players;

    public NpcRefreshService(NpcDefinitionRepository definitions, NpcSpawner spawner,
            NpcPlacementRepository placements, NpcRefreshLoader loader, NpcReloadService reloader,
            Supplier<List<? extends Player>> players) {
        this.definitions = Objects.requireNonNull(definitions);
        this.spawner = Objects.requireNonNull(spawner);
        this.placements = Objects.requireNonNull(placements);
        this.loader = Objects.requireNonNull(loader);
        this.reloader = Objects.requireNonNull(reloader);
        this.players = Objects.requireNonNull(players);
    }

    /**
     * Runs one update: files into the database, then every recorded NPC is
     * resolved, its screen closed and its definition respawned in place.
     * An old NPC is removed only after its replacement was spawned, so a
     * failed spawn keeps the old individual for the next run.
     */
    public RefreshResult refresh(Path npcDirectory, Path tradeDirectory, String format)
            throws IOException, SQLException {
        var reloadedTrades = reloader.reloadTrades(tradeDirectory, format);
        var reload = reloader.reload(npcDirectory, format);
        var present = new ArrayList<Entity>();
        int missing = 0;
        for (var result : loader.load(placements.placements()).join()) {
            if (result.status() == NpcRefreshLoader.Status.READY) present.add(result.entity());
            else if (result.status() == NpcRefreshLoader.Status.MISSING) missing++;
        }
        var old = markOld(present);
        closeViews(old, players.get());
        int updated = 0;
        int failed = 0;
        for (Entity entity : old) {
            try {
                if (respawn(List.of(entity)).isEmpty()) {
                    failed++;
                    continue;
                }
                placements.remove(entity.getUniqueId());
                entity.remove();
                updated++;
            } catch (RuntimeException | SQLException e) {
                failed++;
            }
        }
        var names = new ArrayList<String>();
        for (int id : reload.applied()) {
            names.add(definitions.npc(id).map(npc -> npc.name()).orElse(String.valueOf(id)));
        }
        return new RefreshResult(updated, failed, missing,
                reload.failed().size() + reloadedTrades.failed().size(), names);
    }

    /** Tags and returns the currently managed NPCs among the given entities of every world. */
    public List<Entity> markOld(Collection<? extends Entity> entities) {
        var old = new ArrayList<Entity>();
        for (Entity entity : entities) {
            if (!NpcSpawner.isManaged(entity)) continue;
            entity.addScoreboardTag(OLD_TAG);
            old.add(entity);
        }
        return old;
    }

    /** The entities marked by an earlier selection. */
    public List<Entity> oldNpcs(Collection<? extends Entity> entities) {
        var old = new ArrayList<Entity>();
        for (Entity entity : entities) {
            if (entity.getScoreboardTags().contains(OLD_TAG)) old.add(entity);
        }
        return old;
    }

    /**
     * Closes the open trade screens of the given old NPCs and clears their ticket,
     * so a trade from the stale session cannot complete. Other screens are untouched.
     */
    public List<Player> closeViews(Collection<? extends Entity> oldNpcs, Collection<? extends Player> players) {
        var ids = new HashSet<UUID>();
        for (Entity npc : oldNpcs) ids.add(npc.getUniqueId());
        var closed = new ArrayList<Player>();
        for (Player player : players) {
            if (!(player.getOpenInventory().getTopInventory() instanceof MerchantInventory inventory)) continue;
            Merchant merchant = inventory.getMerchant();
            if (!(merchant instanceof Entity trader) || !ids.contains(trader.getUniqueId())) continue;
            inventory.setItem(0, null);
            player.closeInventory();
            closed.add(player);
        }
        return closed;
    }

    /**
     * Spawns the stored definition of each old NPC at that entity's world and
     * current location, keeping its NPC ID. Entities without a stored definition
     * are skipped.
     */
    public List<Villager> respawn(Collection<? extends Entity> oldNpcs) throws SQLException {
        var spawned = new ArrayList<Villager>();
        for (Entity old : oldNpcs) {
            Integer id = NpcSpawner.definitionId(old);
            if (id == null) continue;
            var stored = definitions.npc(id);
            if (stored.isEmpty()) continue;
            var definition = stored.get();
            spawned.add(spawner.spawn(new NpcDefinition(definition.id(), definition.name()),
                    NpcAppearance.from(definition), old.getLocation()));
        }
        return spawned;
    }
}
