package jp.tyokore.kenkoku.presentation.npc;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import jp.tyokore.kenkoku.application.point.PointListService;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.domain.npc.NpcGuiType;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcGuiSettings;
import jp.tyokore.kenkoku.infrastructure.npc.NpcSpawner;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import jp.tyokore.kenkoku.presentation.point.PointMerchantListener;
import jp.tyokore.kenkoku.presentation.point.PointSelection;
import jp.tyokore.kenkoku.presentation.point.TeleportContext;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TeleportNpcListenerTest {
    @TempDir Path directory;

    private final Player player = mock(Player.class);
    private final PointListService points = mock(PointListService.class);
    private final PointMerchantListener merchants = mock(PointMerchantListener.class);
    private final PointSelection selection = mock(PointSelection.class);
    private final NpcDialog dialogs = mock(NpcDialog.class);

    @org.junit.jupiter.api.BeforeEach void giveThePlayerAnId() {
        when(player.getUniqueId()).thenReturn(java.util.UUID.randomUUID());
    }

    @org.junit.jupiter.api.AfterEach void clearTheContext() {
        TeleportContext.clear();
    }

    @Test void closingTheInventoryClearsTheNpcContext() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var listener = listener(repository(store), new NpcGuiSettings(NpcGuiType.SKRIPT, "kenkoku-points", ""));
            topInventory(mock(InventoryHolder.class));

            listener.onInteract(event(managed(2)));
            assertTrue(TeleportContext.peek(player.getUniqueId()).isPresent());

            var close = mock(InventoryCloseEvent.class);
            when(close.getPlayer()).thenReturn(player);
            listener.onClose(close);

            assertTrue(TeleportContext.peek(player.getUniqueId()).isEmpty());
        }
    }

    @Test void skriptWithoutAnOpenedGuiDiscardsTheNpcContext() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var listener = listener(repository(store), new NpcGuiSettings(NpcGuiType.SKRIPT, "kenkoku-points", ""));
            topInventory(player);

            listener.onInteract(event(managed(2)));

            verify(player).performCommand("kenkoku-points");
            assertTrue(TeleportContext.peek(player.getUniqueId()).isEmpty());
        }
    }

    @Test void directCommandHasNoNpcContext() {
        assertTrue(TeleportContext.peek(player.getUniqueId()).isEmpty());
    }

    @Test void skriptRunsTheConfiguredCommandOnlyForTeleportNpcs() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var repository = repository(store);
            var listener = listener(repository, new NpcGuiSettings(NpcGuiType.SKRIPT, "kenkoku-points", ""));
            topInventory(mock(InventoryHolder.class));

            var trade = event(managed(1));
            listener.onInteract(trade);
            verify(trade, never()).setCancelled(true);
            verify(player, never()).performCommand(anyString());

            var guide = event(managed(2));
            listener.onInteract(guide);
            verify(guide).setCancelled(true);
            verify(player).performCommand("kenkoku-points");
        }
    }

    @Test void skriptWithoutACommandExplainsThatTheListIsUnavailable() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var listener = listener(repository(store), new NpcGuiSettings(NpcGuiType.SKRIPT, "", ""));
            topInventory(player);

            listener.onInteract(event(managed(2)));

            verify(player).sendMessage(contains("利用できません"));
            verify(player, never()).performCommand(anyString());
            assertTrue(TeleportContext.peek(player.getUniqueId()).isEmpty());
        }
    }

    @Test void normalUsesTheMerchantScreenAndReportsAnEmptyList() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            when(points.list(eq(player), anyDouble(), any(NpcFileDefinition.Option.class))).thenReturn(List.of());
            var listener = listener(repository(store), new NpcGuiSettings(NpcGuiType.NORMAL, "", ""));

            listener.onInteract(event(managed(2)));

            verify(player).sendMessage(contains("近くにポイントはありません"));
            verify(merchants, never()).register(any());
            verify(player, never()).openMerchant(any(), anyBoolean());
        }
    }

    @Test void originalShowsADialogWhoseEntryRunsTheSharedTeleport() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var entry = new PointListService.Entry(2, "tests", -64, 63, 7, 1000);
            when(points.list(eq(player), anyDouble(), any(NpcFileDefinition.Option.class))).thenReturn(List.of(entry));
            var listener = listener(repository(store), new NpcGuiSettings(NpcGuiType.ORIGINAL, "", ""));

            listener.onInteract(event(managed(2)));

            @SuppressWarnings("unchecked")
            ArgumentCaptor<List<NpcDialog.Entry>> captured = ArgumentCaptor.forClass(List.class);
            verify(dialogs).show(eq(player), eq(NpcDialog.Screen.WARP), any(String.class), any(Component.class), eq(null), captured.capture(), eq(1));
            assertEquals(1, captured.getValue().size());
            captured.getValue().get(0).action().run();
            verify(selection).select(player, 2);
        }
    }

    @Test void originalPassesTheNpcOptionToTheList() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            repository.save(new NpcFileDefinition(2, "Guide", NpcFileDefinition.Type.TELEPORT, null, 1, null,
                    List.of(), new NpcFileDefinition.Option(20.0, true)));
            when(points.list(eq(player), anyDouble(), any(NpcFileDefinition.Option.class))).thenReturn(List.of());
            var listener = listener(repository, new NpcGuiSettings(NpcGuiType.ORIGINAL, "", ""));

            listener.onInteract(event(managed(2)));

            var option = ArgumentCaptor.forClass(NpcFileDefinition.Option.class);
            verify(points).list(eq(player), eq(20.0), option.capture());
            assertEquals(20.0, option.getValue().effectivePointRadius());
        }
    }

    @Test void quittingForgetsThePointsOfThePlayer() {
        var listener = listener(mock(NpcDefinitionRepository.class), new NpcGuiSettings(NpcGuiType.NORMAL, "", ""));
        var quit = mock(PlayerQuitEvent.class);
        when(quit.getPlayer()).thenReturn(player);
        TeleportContext.set(player.getUniqueId(),
                new TeleportContext.Context(2, NpcFileDefinition.Option.EMPTY));

        listener.onQuit(quit);

        verify(points).forget(player.getUniqueId());
        assertTrue(TeleportContext.peek(player.getUniqueId()).isEmpty());
    }

    @Test void ignoresUnmanagedVillagers() {
        var listener = listener(mock(NpcDefinitionRepository.class), new NpcGuiSettings(NpcGuiType.NORMAL, "", ""));
        Villager villager = mock(Villager.class);
        when(villager.getScoreboardTags()).thenReturn(new HashSet<>());
        var event = mock(PlayerInteractEntityEvent.class);
        when(event.getRightClicked()).thenReturn(villager);

        listener.onInteract(event);

        verify(event, never()).setCancelled(anyBoolean());
        verify(player, never()).performCommand(anyString());
    }

    /**
     * The top inventory after a Skript command: the player's own crafting grid when no GUI opened,
     * otherwise the GUI's holder.
     */
    private void topInventory(InventoryHolder holder) {
        InventoryView view = mock(InventoryView.class);
        Inventory inventory = mock(Inventory.class);
        when(player.getOpenInventory()).thenReturn(view);
        when(view.getTopInventory()).thenReturn(inventory);
        when(inventory.getHolder()).thenReturn(holder);
    }

    private TeleportNpcListener listener(NpcDefinitionRepository repository, NpcGuiSettings settings) {
        return new TeleportNpcListener(repository, settings, points, merchants, selection, dialogs,
                new jp.tyokore.kenkoku.infrastructure.currency.CurrencySettings("共通", "G"),
                () -> mock(org.bukkit.inventory.ItemStack.class));
    }

    private static NpcDefinitionRepository repository(JdbcStore store) throws Exception {
        var repository = new NpcDefinitionRepository(store);
        repository.save(new NpcFileDefinition(1, "Shop", NpcFileDefinition.Type.TRADE, null, 1, null, List.of()));
        repository.save(new NpcFileDefinition(2, "Guide", NpcFileDefinition.Type.TELEPORT, null, 1, null, List.of()));
        return repository;
    }

    private PlayerInteractEntityEvent event(Villager npc) {
        var event = mock(PlayerInteractEntityEvent.class);
        when(event.getRightClicked()).thenReturn(npc);
        when(event.getPlayer()).thenReturn(player);
        return event;
    }

    private static Villager managed(int id) {
        Villager npc = mock(Villager.class);
        Set<String> tags = new HashSet<>(Set.of(NpcSpawner.MANAGED_TAG));
        when(npc.getScoreboardTags()).thenReturn(tags);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(npc.getPersistentDataContainer()).thenReturn(data);
        when(data.get(NpcSpawner.ID_KEY, PersistentDataType.INTEGER)).thenReturn(id);
        return npc;
    }
}
