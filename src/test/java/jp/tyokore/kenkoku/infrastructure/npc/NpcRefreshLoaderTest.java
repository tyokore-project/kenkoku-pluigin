package jp.tyokore.kenkoku.infrastructure.npc;

import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.npc.NpcPlacementRepository.Placement;
import jp.tyokore.kenkoku.infrastructure.npc.NpcRefreshLoader.Status;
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
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        Entity entity = mock(Entity.class);
        when(world.getEntity(ready.entity())).thenReturn(entity);

        var results = loader.load(List.of(ready, missing, unknownWorld)).join();

        assertEquals(Status.READY, results.get(0).status());
        assertSame(entity, results.get(0).entity());
        assertEquals(Status.MISSING, results.get(1).status());
        assertEquals(Status.FAILED, results.get(2).status());
    }

    @Test void loadsAnUnloadedChunkSynchronously() {
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(false);
        when(world.isChunkGenerated(anyInt(), anyInt())).thenReturn(true);

        loader.load(List.of(placement("world", 0, 0))).join();

        verify(world).getChunkAt(0, 0);
    }

    @Test void doesNotGenerateAnUngeneratedChunk() {
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(false);
        when(world.isChunkGenerated(anyInt(), anyInt())).thenReturn(false);

        var results = loader.load(List.of(placement("world", 0, 0))).join();

        assertEquals(Status.MISSING, results.getFirst().status());
        verify(world, never()).getChunkAt(anyInt(), anyInt());
    }

    @Test void doesNotLoadAnAlreadyLoadedChunk() {
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);

        loader.load(List.of(placement("world", 0, 0))).join();

        verify(world, never()).getChunkAt(anyInt(), anyInt());
    }

    @Test void reportsFailedLoads() {
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(false);
        when(world.isChunkGenerated(anyInt(), anyInt())).thenReturn(true);
        when(world.getChunkAt(anyInt(), anyInt())).thenThrow(new IllegalStateException("boom"));

        assertEquals(Status.FAILED, loader.load(List.of(placement("world", 0, 0))).join().getFirst().status());
    }

    private static Placement placement(String world, double x, double z) {
        return new Placement(1, UUID.randomUUID(), world, x, 64, z, 0, 0);
    }
}
