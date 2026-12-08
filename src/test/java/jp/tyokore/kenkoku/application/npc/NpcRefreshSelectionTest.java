package jp.tyokore.kenkoku.application.npc;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import jp.tyokore.kenkoku.infrastructure.npc.NpcPlacementRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcRefreshLoader;
import jp.tyokore.kenkoku.infrastructure.npc.NpcSpawner;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcPlacementRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcRefreshLoader;
import jp.tyokore.kenkoku.infrastructure.npc.NpcSpawner;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NpcRefreshSelectionTest {
    private final NpcRefreshService service = new NpcRefreshService(mock(NpcDefinitionRepository.class), new NpcSpawner(), mock(NpcPlacementRepository.class), mock(NpcRefreshLoader.class), mock(NpcReloadService.class), List::of);
    private final World overworld = mock(World.class);
    private final World nether = mock(World.class);

    @Test void marksOnlyManagedNpcs() {
        Entity villager = mock(Entity.class);
        when(villager.getScoreboardTags()).thenReturn(new HashSet<>());
        Entity managed = managed(overworld, 11);

        assertEquals(List.of(managed), service.markOld(List.of(villager, managed)));
        assertTrue(managed.getScoreboardTags().contains(NpcRefreshService.OLD_TAG));
        assertFalse(villager.getScoreboardTags().contains(NpcRefreshService.OLD_TAG));
    }

    @Test void newIndividualsAreNotSelectedAfterMarking() {
        Entity old = managed(overworld, 11);
        service.markOld(List.of(old));
        Entity spawnedLater = managed(overworld, 12);

        assertEquals(List.of(old), service.oldNpcs(List.of(old, spawnedLater)));
        assertFalse(spawnedLater.getScoreboardTags().contains(NpcRefreshService.OLD_TAG));
    }

    @Test void selectsManagedNpcsAcrossWorlds() {
        Entity first = managed(overworld, 1);
        Entity second = managed(nether, 2);

        assertEquals(List.of(first, second), service.markOld(List.of(first, second)));
        assertEquals(List.of(first, second), service.oldNpcs(List.of(first, second)));
    }

    private static Entity managed(World world, int id) {
        Entity entity = mock(Entity.class);
        Set<String> tags = new HashSet<>(Set.of(NpcSpawner.MANAGED_TAG));
        when(entity.getWorld()).thenReturn(world);
        when(entity.getScoreboardTags()).thenReturn(tags);
        when(entity.addScoreboardTag(anyString())).thenAnswer(call -> tags.add(call.getArgument(0)));
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(entity.getPersistentDataContainer()).thenReturn(data);
        when(data.get(NpcSpawner.ID_KEY, PersistentDataType.INTEGER)).thenReturn(id);
        return entity;
    }
}
