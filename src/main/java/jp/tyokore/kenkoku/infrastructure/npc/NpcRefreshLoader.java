package jp.tyokore.kenkoku.infrastructure.npc;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import jp.tyokore.kenkoku.infrastructure.npc.NpcPlacementRepository.Placement;
import org.bukkit.World;
import org.bukkit.entity.Entity;

/**
 * Resolves placed NPC entities, loading their chunks first.
 * It runs on the server thread and loads chunks synchronously: waiting there
 * on an asynchronous chunk load would deadlock the server, because the load
 * itself needs that thread. Each placement ends as ready, missing or failed.
 */
public final class NpcRefreshLoader {
    public enum Status { READY, MISSING, FAILED }

    public record Result(Placement placement, Status status, Entity entity, Throwable failure) {}

    private final Function<String, World> worlds;

    public NpcRefreshLoader(Function<String, World> worlds) {
        this.worlds = Objects.requireNonNull(worlds);
    }

    public CompletableFuture<List<Result>> load(List<Placement> placements) {
        var results = new ArrayList<Result>();
        for (Placement placement : placements) results.add(loadOne(placement));
        return CompletableFuture.completedFuture(results);
    }

    private Result loadOne(Placement placement) {
        World world = worlds.apply(placement.world());
        if (world == null) {
            return new Result(placement, Status.FAILED, null, new IllegalStateException("World is not loaded"));
        }
        int chunkX = Math.floorDiv((int) Math.floor(placement.x()), 16);
        int chunkZ = Math.floorDiv((int) Math.floor(placement.z()), 16);
        try {
            if (!world.isChunkLoaded(chunkX, chunkZ)) {
                // Never generate terrain: a placement in an ungenerated chunk is missing.
                if (!world.isChunkGenerated(chunkX, chunkZ)) {
                    return new Result(placement, Status.MISSING, null, null);
                }
                world.getChunkAt(chunkX, chunkZ);
            }
        } catch (RuntimeException e) {
            return new Result(placement, Status.FAILED, null, e);
        }
        Entity entity = world.getEntity(placement.entity());
        return entity == null ? new Result(placement, Status.MISSING, null, null)
                : new Result(placement, Status.READY, entity, null);
    }
}
