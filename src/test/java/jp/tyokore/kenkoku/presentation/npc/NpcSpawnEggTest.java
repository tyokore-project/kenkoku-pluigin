package jp.tyokore.kenkoku.presentation.npc;

import java.nio.file.Path;
import java.util.List;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcSpawner;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NpcSpawnEggTest {
    @TempDir Path directory;

    private final World world = mock(World.class);
    private final Player player = mock(Player.class);

    @Test void rejectsUnregisteredIds() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        try (var store = JdbcStore.open(directory)) {
            var listener = listener(store);
            assertFalse(listener.place(player, 5, new Location(world, 0, 64, 0)));
            verify(world, never()).spawn(any(Location.class), eq(Villager.class), org.mockito.ArgumentMatchers.<java.util.function.Consumer<? super Villager>>any());
            verify(player).sendMessage(contains("未登録"));
        }
    }

    @Test void requiresPermission() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(false);
        when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));
        try (var store = JdbcStore.open(directory)) {
            var listener = listener(store);
            assertFalse(listener.place(player, 5, new Location(world, 0, 64, 0)));
            verify(world, never()).spawn(any(Location.class), eq(Villager.class), org.mockito.ArgumentMatchers.<java.util.function.Consumer<? super Villager>>any());
            verify(player).sendMessage(contains("権限"));
        }
    }

    @Test void spawnsRegisteredNpcsAtTheGivenLocation() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        var location = new Location(world, 10.5, 70, -3.5);
        when(world.spawn(eq(location), eq(Villager.class), org.mockito.ArgumentMatchers.<java.util.function.Consumer<? super Villager>>any()))
                .thenAnswer(call -> mock(Villager.class));
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            repository.save(new NpcFileDefinition(7, "Shop", NpcFileDefinition.Type.TRADE, null, 1, null, List.of()));
            var listener = new NpcSpawnEggListener(repository, new NpcSpawner());

            assertTrue(listener.place(player, 7, location));
            verify(world).spawn(eq(location), eq(Villager.class),
                    org.mockito.ArgumentMatchers.<java.util.function.Consumer<? super Villager>>any());
        }
    }

    @Test void readsTheNpcIdFromTheEggItem() {
        ItemStack item = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(item.getType()).thenReturn(Material.VILLAGER_SPAWN_EGG);
        when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        when(data.get(NpcSpawnEggListener.NPC_ID_KEY, PersistentDataType.INTEGER)).thenReturn(9);

        assertEquals(9, NpcSpawnEggListener.npcId(item));
        assertNull(NpcSpawnEggListener.npcId(null));
        assertNull(NpcSpawnEggListener.npcId(mock(ItemStack.class)));
    }

    private NpcSpawnEggListener listener(JdbcStore store) throws Exception {
        return new NpcSpawnEggListener(new NpcDefinitionRepository(store), new NpcSpawner());
    }
}
