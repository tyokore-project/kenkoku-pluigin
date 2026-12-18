package jp.tyokore.kenkoku.infrastructure.npc;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import jp.tyokore.kenkoku.infrastructure.npc.NpcPlacementRepository.Placement;
import jp.tyokore.kenkoku.infrastructure.npc.NpcRefreshLoader.Status;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NpcRefreshLoaderTest {
    private final World world = mock(World.class);
    private final NpcRefreshLoader loader = new NpcRefreshLoader(name -> name.equals("world") ? world : null);

    @Test void reportsReadyMissingAndFailedPerPlacement() {
        var ready = placement("world", 3, 5);
        var missing = placement("world", 20, 5);
        var unknownWorld = placement("nether", 0, 0);
        Chunk chunk = mock(Chunk.class);
        when(world.getChunkAtAsync(anyInt(), anyInt(), eq(false))).thenReturn(CompletableFuture.completedFuture(chunk));
        Entity entity = mock(Entity.class);
        when(world.getEntity(ready.entity())).thenReturn(entity);

        var results = loader.load(List.of(ready, missing, unknownWorld)).join();

        assertEquals(Status.READY, results.get(0).status());
        assertSame(entity, results.get(0).entity());
        assertEquals(Status.MISSING, results.get(1).status());
        assertEquals(Status.FAILED, results.get(2).status());
        verify(world, never()).getChunkAtAsync(anyInt(), anyInt(), eq(true));
    }

    @Test void staysPendingUntilTheChunkLoadFinishes() {
        var pending = new CompletableFuture<Chunk>();
        when(world.getChunkAtAsync(anyInt(), anyInt(), eq(false))).thenReturn(pending);

        var future = loader.load(List.of(placement("world", 0, 0)));

        assertFalse(future.isDone());
        pending.complete(mock(Chunk.class));
        assertEquals(Status.MISSING, future.join().getFirst().status());
    }

    @Test void processesMultipleRegionsOneChunkAtATime() {
        Chunk chunk = mock(Chunk.class);
        when(world.getChunkAtAsync(anyInt(), anyInt(), eq(false))).thenReturn(CompletableFuture.completedFuture(chunk));

        loader.load(List.of(placement("world", 0, 0), placement("world", -1, -9))).join();

        verify(world).getChunkAtAsync(0, 0, false);
        verify(world).getChunkAtAsync(-1, -1, false);
    }

    @Test void reportsFailedLoads() {
        when(world.getChunkAtAsync(anyInt(), anyInt(), eq(false)))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("boom")));

        assertEquals(Status.FAILED, loader.load(List.of(placement("world", 0, 0))).join().getFirst().status());
    }

    private static Placement placement(String world, double x, double z) {
        return new Placement(1, UUID.randomUUID(), world, x, 64, z, 0, 0);
    }
}
