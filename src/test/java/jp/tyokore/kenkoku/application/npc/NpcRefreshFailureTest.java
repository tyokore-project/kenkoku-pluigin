package jp.tyokore.kenkoku.application.npc;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcPlacementRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcPlacementRepository.Placement;
import jp.tyokore.kenkoku.infrastructure.npc.NpcRefreshLoader;
import jp.tyokore.kenkoku.infrastructure.npc.NpcSpawner;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NpcRefreshFailureTest {
    private final NpcDefinitionRepository definitions = mock(NpcDefinitionRepository.class);
    private final NpcSpawner spawner = mock(NpcSpawner.class);
    private final NpcPlacementRepository placements = mock(NpcPlacementRepository.class);
    private final NpcRefreshLoader loader = mock(NpcRefreshLoader.class);
    private final NpcReloadService reloader = mock(NpcReloadService.class);
    private final Supplier<List<? extends Player>> players = List::of;

    @Test void keepsTheOldNpcWhenItsReplacementFailsAndCompletesOnRetry() throws Exception {
        Villager first = managed(7);
        Villager second = managed(8);
        when(reloader.reloadTrades(any(), anyString())).thenReturn(new NpcReloadService.ReloadResult(List.of(), List.of()));
        when(reloader.reload(any(), anyString())).thenReturn(new NpcReloadService.ReloadResult(List.of(), List.of()));
        when(loader.load(any())).thenReturn(CompletableFuture.completedFuture(List.of(
                new NpcRefreshLoader.Result(placement(7), NpcRefreshLoader.Status.READY, first, null),
                new NpcRefreshLoader.Result(placement(8), NpcRefreshLoader.Status.READY, second, null),
                new NpcRefreshLoader.Result(placement(9), NpcRefreshLoader.Status.MISSING, null, null))));
        when(definitions.npc(anyInt())).thenReturn(Optional.of(
                new NpcFileDefinition(1, "Npc", NpcFileDefinition.Type.TRADE, null, 1, null, List.of())));
        when(spawner.spawn(any(), any(), any()))
                .thenReturn(mock(Villager.class))
                .thenThrow(new IllegalStateException("spawn failed"));

        var service = new NpcRefreshService(definitions, spawner, placements, loader, reloader, players);
        var result = service.refresh(Path.of("npcs"), Path.of("trades"), "hocon");

        assertEquals(new NpcRefreshService.RefreshResult(1, 1, 1, 0, List.of()), result);
        verify(placements).remove(first.getUniqueId());
        verify(placements, never()).remove(second.getUniqueId());
        verify(first).remove();
        verify(second, never()).remove();

        doReturn(mock(Villager.class)).when(spawner).spawn(any(), any(), any());
        var retried = service.refresh(Path.of("npcs"), Path.of("trades"), "hocon");

        assertEquals(new NpcRefreshService.RefreshResult(2, 0, 1, 0, List.of()), retried);
        verify(placements).remove(second.getUniqueId());
        verify(second).remove();
    }

    private static Placement placement(int npcId) {
        return new Placement(npcId, UUID.randomUUID(), "world", 0, 64, 0, 0, 0);
    }

    private static Villager managed(int id) {
        Villager npc = mock(Villager.class);
        when(npc.getUniqueId()).thenReturn(UUID.randomUUID());
        when(npc.getLocation()).thenReturn(new Location(mock(World.class), 0, 64, 0));
        when(npc.getScoreboardTags()).thenReturn(new java.util.HashSet<>(
                java.util.Set.of(NpcSpawner.MANAGED_TAG)));
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(npc.getPersistentDataContainer()).thenReturn(data);
        when(data.get(NpcSpawner.ID_KEY, PersistentDataType.INTEGER)).thenReturn(id);
        return npc;
    }
}
