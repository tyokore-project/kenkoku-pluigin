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
 * Chunks are loaded one at a time and never generated, so many placements do
 * not load the world at once. The returned future is still pending while a
 * chunk is loading; each placement then ends as ready, missing or failed.
 */
public final class NpcRefreshLoader {
    public enum Status { READY, MISSING, FAILED }

    public record Result(Placement placement, Status status, Entity entity, Throwable failure) {}

    private final Function<String, World> worlds;

    public NpcRefreshLoader(Function<String, World> worlds) {
        this.worlds = Objects.requireNonNull(worlds);
    }

    public CompletableFuture<List<Result>> load(List<Placement> placements) {
        List<Result> results = new ArrayList<>();
        CompletableFuture<List<Result>> chain = CompletableFuture.completedFuture(results);
        for (Placement placement : placements) {
            chain = chain.thenCompose(done -> loadOne(placement)
                    .thenApply(result -> { done.add(result); return done; }));
        }
        return chain;
    }

    private CompletableFuture<Result> loadOne(Placement placement) {
        World world = worlds.apply(placement.world());
        if (world == null) {
            return CompletableFuture.completedFuture(
                    new Result(placement, Status.FAILED, null, new IllegalStateException("World is not loaded")));
        }
        int chunkX = Math.floorDiv((int) Math.floor(placement.x()), 16);
        int chunkZ = Math.floorDiv((int) Math.floor(placement.z()), 16);
        return world.getChunkAtAsync(chunkX, chunkZ, false).thenApply(chunk -> {
            Entity entity = chunk == null ? null : world.getEntity(placement.entity());
            return entity == null ? new Result(placement, Status.MISSING, null, null)
                    : new Result(placement, Status.READY, entity, null);
        }).exceptionally(failure -> new Result(placement, Status.FAILED, null, failure));
    }
}
