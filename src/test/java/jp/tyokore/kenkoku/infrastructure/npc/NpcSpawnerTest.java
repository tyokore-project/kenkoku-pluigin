package jp.tyokore.kenkoku.infrastructure.npc;

import jp.tyokore.kenkoku.domain.npc.NpcDefinition;

import java.util.HashSet;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Villager;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class NpcSpawnerTest {
    @Test void spawnsWithDefinitionIdManagedTagAndExactLocation() {
        World world = mock(World.class);
        Villager npc = mock(Villager.class);
        var tags = new HashSet<String>();
        when(npc.getScoreboardTags()).thenReturn(tags);
        when(npc.addScoreboardTag(anyString())).thenAnswer(call -> tags.add(call.getArgument(0)));
        var data = mock(PersistentDataContainer.class);
        when(npc.getPersistentDataContainer()).thenReturn(data);
        Integer[] storedId = {null};
        doAnswer(call -> { storedId[0] = call.getArgument(2); return null; })
                .when(data).set(eq(NpcSpawner.ID_KEY), eq(PersistentDataType.INTEGER), anyInt());
        when(data.get(NpcSpawner.ID_KEY, PersistentDataType.INTEGER)).thenAnswer(call -> storedId[0]);
        var location = new Location(world, 1.5, 64, -4.5, 90, 30);
        when(world.spawn(eq(location), eq(Villager.class), org.mockito.ArgumentMatchers.<Consumer<? super Villager>>any()))
                .thenAnswer(call -> { Consumer<Villager> setup = call.getArgument(2); setup.accept(npc); return npc; });
        Villager result = new NpcSpawner().spawn(new NpcDefinition(7, "Shop"), location);
        assertSame(npc, result);
        assertEquals(7, NpcSpawner.definitionId(npc));
        assertTrue(NpcSpawner.isManaged(npc));
        verify(world).spawn(eq(location), eq(Villager.class), org.mockito.ArgumentMatchers.<Consumer<? super Villager>>any());
        verify(npc).setAI(false);
        verify(npc).setPersistent(true);
        tags.clear();
        assertFalse(NpcSpawner.isManaged(npc));
        assertFalse(NpcSpawner.isManaged(mock(Entity.class)));
    }

    @Test void rejectsMissingWorldAndInvalidDefinition() {
        assertThrows(IllegalArgumentException.class, () -> new NpcDefinition(0, "Shop"));
        assertThrows(IllegalArgumentException.class, () -> new NpcDefinition(1, " "));
        assertThrows(IllegalArgumentException.class, () -> new NpcSpawner().spawn(new NpcDefinition(1, "Shop"), new Location(null, 0, 0, 0)));
    }
}
