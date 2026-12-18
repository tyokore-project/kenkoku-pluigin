package jp.tyokore.kenkoku.application.npc;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcPlacementRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcRefreshLoader;
import jp.tyokore.kenkoku.infrastructure.npc.NpcSpawner;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Villager;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NpcRefreshPositionTest {
    @TempDir Path directory;

    @Test void respawnsEachOldNpcAtItsOwnWorldAndPositionWithTheSameId() throws Exception {
        World overworld = mock(World.class);
        World nether = mock(World.class);
        var spawnedAt = new ArrayList<Location>();
        var setups = new ArrayList<Consumer<? super Villager>>();
        for (World world : List.of(overworld, nether)) {
            when(world.spawn(any(Location.class), eq(Villager.class),
                    org.mockito.ArgumentMatchers.<Consumer<? super Villager>>any()))
                    .thenAnswer(call -> {
                        spawnedAt.add(call.getArgument(0));
                        setups.add(call.getArgument(2));
                        return mock(Villager.class);
                    });
        }
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            repository.save(new NpcFileDefinition(7, "Seven", NpcFileDefinition.Type.TRADE, null, 1, null, List.of()));
            repository.save(new NpcFileDefinition(8, "Eight", NpcFileDefinition.Type.TRADE, null, 1, null, List.of()));
            var service = new NpcRefreshService(repository, new NpcSpawner(),
                    mock(NpcPlacementRepository.class), mock(NpcRefreshLoader.class),
                    mock(NpcReloadService.class), List::of);
            var first = new Location(overworld, 10.5, 70, -3.5, 90, 30);
            var second = new Location(nether, -2.5, 40, 8.5);
            Entity oldFirst = managed(7, first);
            Entity oldSecond = managed(8, second);

            var spawned = service.respawn(List.of(oldFirst, oldSecond));

            assertEquals(2, spawned.size());
            assertEquals(List.of(first, second), spawnedAt);
            assertEquals(7, applyAndRead(setups.get(0)));
            assertEquals(8, applyAndRead(setups.get(1)));
            verify(oldFirst, never()).remove();
        }
    }

    private static Entity managed(int id, Location location) {
        Entity entity = mock(Entity.class);
        when(entity.getLocation()).thenReturn(location);
        when(entity.getScoreboardTags()).thenReturn(new HashSet<>(Set.of(NpcSpawner.MANAGED_TAG)));
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(entity.getPersistentDataContainer()).thenReturn(data);
        when(data.get(NpcSpawner.ID_KEY, PersistentDataType.INTEGER)).thenReturn(id);
        return entity;
    }

    private static Integer applyAndRead(Consumer<? super Villager> setup) {
        Villager npc = mock(Villager.class);
        Set<String> tags = new HashSet<>();
        when(npc.getScoreboardTags()).thenReturn(tags);
        when(npc.addScoreboardTag(anyString())).thenAnswer(call -> tags.add(call.getArgument(0)));
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(npc.getPersistentDataContainer()).thenReturn(data);
        Integer[] stored = {null};
        doAnswer(call -> { stored[0] = call.getArgument(2); return null; })
                .when(data).set(eq(NpcSpawner.ID_KEY), eq(PersistentDataType.INTEGER), anyInt());
        when(data.get(NpcSpawner.ID_KEY, PersistentDataType.INTEGER)).thenAnswer(call -> stored[0]);
        setup.accept(npc);
        return NpcSpawner.definitionId(npc);
    }
}
