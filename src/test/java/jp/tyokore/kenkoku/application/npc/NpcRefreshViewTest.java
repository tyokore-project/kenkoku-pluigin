package jp.tyokore.kenkoku.application.npc;

import java.util.List;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.MerchantInventory;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcPlacementRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcRefreshLoader;
import jp.tyokore.kenkoku.infrastructure.npc.NpcSpawner;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NpcRefreshViewTest {
    private final NpcRefreshService service = new NpcRefreshService(mock(NpcDefinitionRepository.class), new NpcSpawner(), mock(NpcPlacementRepository.class), mock(NpcRefreshLoader.class), mock(NpcReloadService.class), List::of);

    private record View(Player player, MerchantInventory inventory) {}

    @Test void closesOnlyTheTradeScreensOfOldNpcsAndClearsTheirTicket() {
        Villager oldNpc = npc();
        Villager otherNpc = npc();
        View tradingOld = trading(oldNpc);
        View tradingOther = trading(otherNpc);
        Player inChest = mock(Player.class);
        InventoryView chestView = mock(InventoryView.class);
        when(inChest.getOpenInventory()).thenReturn(chestView);
        when(chestView.getTopInventory()).thenReturn(mock(Inventory.class));

        var closed = service.closeViews(List.of(oldNpc),
                List.of(tradingOld.player(), tradingOther.player(), inChest));

        assertEquals(List.of(tradingOld.player()), closed);
        verify(tradingOld.player()).closeInventory();
        verify(tradingOld.inventory()).setItem(0, null);
        verify(tradingOther.player(), never()).closeInventory();
        verify(tradingOther.inventory(), never()).setItem(anyInt(), any());
        verify(inChest, never()).closeInventory();
    }

    private static Villager npc() {
        Villager npc = mock(Villager.class);
        when(npc.getUniqueId()).thenReturn(UUID.randomUUID());
        return npc;
    }

    private static View trading(Villager npc) {
        Player player = mock(Player.class);
        InventoryView view = mock(InventoryView.class);
        MerchantInventory inventory = mock(MerchantInventory.class);
        when(player.getOpenInventory()).thenReturn(view);
        when(view.getTopInventory()).thenReturn(inventory);
        when(inventory.getMerchant()).thenReturn(npc);
        return new View(player, inventory);
    }
}
