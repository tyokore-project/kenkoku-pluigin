package jp.tyokore.kenkoku.presentation.npc;

import java.nio.file.Path;
import java.util.List;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcSpawner;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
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
        assertEquals(9, NpcSpawnEggListener.npcId(npcEgg(Material.VILLAGER_SPAWN_EGG, "npc_spawn_egg", 9)));
        assertNull(NpcSpawnEggListener.npcId(null));
        assertNull(NpcSpawnEggListener.npcId(mock(ItemStack.class)));
    }

    @Test void readsTheNpcIdWhateverTheMaterial() {
        assertEquals(9, NpcSpawnEggListener.npcId(npcEgg(Material.PAPER, "npc_spawn_egg", 9)));
    }

    @Test void readsLegacyEggsThatOnlyCarryTheNpcId() {
        assertEquals(9, NpcSpawnEggListener.npcId(npcEgg(Material.VILLAGER_SPAWN_EGG, null, 9)));
    }

    @Test void ignoresItemsCarryingAnotherIdentifier() {
        assertNull(NpcSpawnEggListener.npcId(npcEgg(Material.VILLAGER_SPAWN_EGG, "wallet", 9)));
        assertNull(NpcSpawnEggListener.npcId(npcEgg(Material.VILLAGER_SPAWN_EGG, "npc_spawn_egg", null)));
    }

    @Test void consumesTheEggInSurvivalButNotInCreative() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));
        when(world.spawn(any(Location.class), eq(Villager.class),
                org.mockito.ArgumentMatchers.<java.util.function.Consumer<? super Villager>>any()))
                .thenAnswer(call -> mock(Villager.class));
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            repository.save(new NpcFileDefinition(7, "Shop", NpcFileDefinition.Type.TRADE, null, 1, null, List.of()));
            var listener = new NpcSpawnEggListener(repository, new NpcSpawner());

            // Survival (and other non-creative modes) consume one egg.
            ItemStack survivalEgg = egg();
            when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
            listener.onInteract(interact(survivalEgg));
            verify(survivalEgg).setAmount(1);

            // Creative leaves the stack untouched.
            ItemStack creativeEgg = egg();
            when(player.getGameMode()).thenReturn(GameMode.CREATIVE);
            listener.onInteract(interact(creativeEgg));
            verify(creativeEgg, never()).setAmount(anyInt());
        }
    }

    private ItemStack egg() {
        ItemStack item = npcEgg(Material.VILLAGER_SPAWN_EGG, "npc_spawn_egg", 7);
        when(item.getAmount()).thenReturn(2);
        return item;
    }

    private ItemStack npcEgg(Material material, String identifier, Integer npcId) {
        ItemStack item = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(item.getType()).thenReturn(material);
        when(item.hasItemMeta()).thenReturn(npcId != null);
        if (npcId != null) {
            when(item.getItemMeta()).thenReturn(meta);
            when(meta.getPersistentDataContainer()).thenReturn(data);
            when(data.get(NpcSpawnEggListener.NPC_ID_KEY, PersistentDataType.INTEGER)).thenReturn(npcId);
            if (identifier != null) {
                when(data.get(jp.tyokore.kenkoku.infrastructure.item.ItemIdentity.KEY,
                        PersistentDataType.STRING)).thenReturn(identifier);
            }
        }
        return item;
    }

    private PlayerInteractEvent interact(ItemStack item) {
        var event = mock(PlayerInteractEvent.class);
        var clicked = mock(Block.class);
        var relative = mock(Block.class);
        when(relative.getLocation()).thenReturn(new Location(world, 0, 64, 0));
        when(clicked.getRelative(any(BlockFace.class))).thenReturn(relative);
        when(event.getAction()).thenReturn(Action.RIGHT_CLICK_BLOCK);
        when(event.getItem()).thenReturn(item);
        when(event.getClickedBlock()).thenReturn(clicked);
        when(event.getBlockFace()).thenReturn(BlockFace.UP);
        when(event.getPlayer()).thenReturn(player);
        return event;
    }

    private NpcSpawnEggListener listener(JdbcStore store) throws Exception {
        return new NpcSpawnEggListener(new NpcDefinitionRepository(store), new NpcSpawner());
    }
}
