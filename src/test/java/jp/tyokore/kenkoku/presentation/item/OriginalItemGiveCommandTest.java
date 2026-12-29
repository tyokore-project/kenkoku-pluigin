package jp.tyokore.kenkoku.presentation.item;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import jp.tyokore.kenkoku.domain.item.OriginalItemDefinitions.Definition;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemFactory;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemRepository;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OriginalItemGiveCommandTest {
    private final OriginalItemRepository items = mock(OriginalItemRepository.class);
    private final OriginalItemFactory factory = mock(OriginalItemFactory.class);
    private final OriginalItemGiveCommand command = new OriginalItemGiveCommand(items, factory);
    private final Player player = mock(Player.class);
    private final Definition potato = new Definition(1, "miner_potato", "minecraft:paper", "ポテト",
            List.of(), Map.of(), List.of());
    private MockedStatic<Bukkit> bukkit;

    @BeforeEach void mockBukkit() {
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(() -> Bukkit.selectEntities(any(), eq("@s"))).thenReturn(List.of(player));
    }

    @AfterEach void closeBukkit() {
        bukkit.close();
    }

    @Test void requiresPermission() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(false);

        assertTrue(command.onCommand(player, null, "kitem", new String[] {"@s", "miner_potato"}));

        verifyNoInteractions(items, factory);
        verify(player, never()).getInventory();
    }

    @Test void rejectsUnknownIdentifiers() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        when(items.find("ghost")).thenReturn(Optional.empty());

        command.onCommand(player, null, "kitem", new String[] {"@s", "ghost"});

        verify(factory, never()).create(any());
        verify(player).sendMessage(contains("未登録"));
    }

    @Test void rejectsInvalidAmounts() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);

        command.onCommand(player, null, "kitem", new String[] {"@s", "miner_potato", "0"});
        command.onCommand(player, null, "kitem", new String[] {"@s", "miner_potato", "abc"});

        verify(items, never()).find(anyString());
    }

    @Test void factoryFailureKeepsDetailsOutOfChat() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        when(items.find("miner_potato")).thenReturn(Optional.of(potato));
        when(factory.create(potato)).thenThrow(new IllegalArgumentException("Unknown material internal"));
        command.onCommand(player, null, "kitem", new String[]{"@s", "miner_potato", "1"});
        verify(player).sendMessage("§c[エラー] §fアイテムを作成できません。定義を確認してください。");
    }

    @Test void givesTheRequestedAmount() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        when(items.find("miner_potato")).thenReturn(Optional.of(potato));
        ItemStack item = mock(ItemStack.class);
        when(item.clone()).thenReturn(item);
        when(factory.create(potato)).thenReturn(item);
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);

        command.onCommand(player, null, "kitem", new String[] {"@s", "miner_potato", "2"});

        verify(inventory, times(2)).addItem(item);
        verify(player).sendMessage(contains("2 個付与"));
    }

    @Test void consoleGivesToTheNamedPlayer() throws Exception {
        CommandSender console = mock(CommandSender.class);
        when(console.hasPermission(anyString())).thenReturn(true);
        Player target = mock(Player.class);
        when(target.getName()).thenReturn("Alice");
        bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(target);
        bukkit.when(() -> Bukkit.selectEntities(any(), eq("@p"))).thenReturn(List.of(target));
        when(items.find("miner_potato")).thenReturn(Optional.of(potato));
        ItemStack item = mock(ItemStack.class);
        when(item.clone()).thenReturn(item);
        when(factory.create(potato)).thenReturn(item);
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(target.getInventory()).thenReturn(inventory);

        command.onCommand(console, null, "kitem", new String[] {"Alice", "miner_potato"});
        // A single-match selector and an online UUID string resolve the same way.
        command.onCommand(console, null, "kitem", new String[] {"@p", "miner_potato"});

        verify(inventory, times(2)).addItem(item);
        verify(console, times(2)).sendMessage(contains("Alice"));
    }

    @Test void rejectsSelectorMatchingSeveralPlayers() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        Player other = mock(Player.class);
        bukkit.when(() -> Bukkit.selectEntities(any(), eq("@a"))).thenReturn(List.of(player, other));

        command.onCommand(player, null, "kitem", new String[] {"@a", "miner_potato"});

        verify(factory, never()).create(any());
        verify(player).sendMessage(contains("1人だけ"));
    }

    @Test void appliesCustomDataPairs() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        when(items.find("miner_potato")).thenReturn(Optional.of(potato));
        ItemStack item = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(item.getItemMeta()).thenReturn(meta);
        when(item.setItemMeta(meta)).thenReturn(true);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        when(factory.create(potato)).thenReturn(item);
        when(item.clone()).thenReturn(item);
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);

        command.onCommand(player, null, "kitem",
                new String[] {"@s", "miner_potato", "1", "kenkoku:sample", "integer:7"});

        verify(data).set(NamespacedKey.fromString("kenkoku:sample"), PersistentDataType.INTEGER, 7);
        verify(inventory).addItem(item);
    }

    @Test void readsDictListAndFlatCustomData() {
        assertEquals(Map.of(NamespacedKey.fromString("kenkoku:a"), "integer:1",
                        NamespacedKey.fromString("kenkoku:b"), "text"),
                OriginalItemGiveCommand.data(new String[] {
                        "{\"kenkoku:a\"=\"integer:1\",\"kenkoku:b\"=\"text\"}"}));
        assertEquals(Map.of(NamespacedKey.fromString("kenkoku:a"), "integer:1"),
                OriginalItemGiveCommand.data(new String[] {"[\"kenkoku:a\", \"integer:1\"]"}));
        assertEquals(Map.of(NamespacedKey.fromString("kenkoku:a"), "integer:1",
                        NamespacedKey.fromString("kenkoku:b"), "text"),
                OriginalItemGiveCommand.data(new String[] {
                        "[\"kenkoku:a\"=\"integer:1\",\"kenkoku:b\"=\"text\"]"}));
        assertEquals(Map.of(NamespacedKey.fromString("kenkoku:a"), "1"),
                OriginalItemGiveCommand.data(new String[] {"kenkoku:a", "1"}));
        assertEquals(Map.of(), OriginalItemGiveCommand.data(new String[] {"{}"}));
        assertEquals(Map.of(), OriginalItemGiveCommand.data(new String[] {}));
        assertEquals(Map.of(NamespacedKey.fromString("kenkoku:a"), "hello world"),
                OriginalItemGiveCommand.data(new String[] {"{\"kenkoku:a\"=\"hello world\"}"}));

        assertThrows(IllegalArgumentException.class,
                () -> OriginalItemGiveCommand.data(new String[] {"{\"kenkoku:a\"=\"1\""}));
        assertThrows(IllegalArgumentException.class,
                () -> OriginalItemGiveCommand.data(new String[] {"{\"kenkoku:a\"}"}));
        assertThrows(IllegalArgumentException.class,
                () -> OriginalItemGiveCommand.data(new String[] {"[\"kenkoku:a\"]"}));
        assertThrows(IllegalArgumentException.class,
                () -> OriginalItemGiveCommand.data(new String[] {"kenkoku:a"}));
    }

    @Test void dropsTheOverflowWhenTheInventoryIsFull() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        when(items.find("miner_potato")).thenReturn(Optional.of(potato));
        ItemStack item = mock(ItemStack.class);
        when(item.clone()).thenReturn(item);
        when(factory.create(potato)).thenReturn(item);
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        var overflow = new java.util.HashMap<Integer, ItemStack>();
        overflow.put(0, item);
        when(inventory.addItem(any())).thenReturn(overflow);
        World world = mock(World.class);
        when(player.getWorld()).thenReturn(world);
        when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));

        command.onCommand(player, null, "kitem", new String[] {"@s", "miner_potato"});

        verify(world).dropItemNaturally(any(Location.class), eq(item));
    }
}
