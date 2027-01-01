package jp.tyokore.kenkoku.presentation.currency;

import java.util.UUID;
import jp.tyokore.kenkoku.presentation.npc.NpcDialog;
import org.mockito.ArgumentCaptor;
import java.util.List;
import java.util.stream.IntStream;
import jp.tyokore.kenkoku.infrastructure.treasury.Exchange.Coin;
import jp.tyokore.kenkoku.infrastructure.treasury.WalletAccounts;
import net.kyori.adventure.text.Component;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;

class WalletMenuTest {
    @Test void originalUsesTheSelectedCurrencyAndNeverWithdraws() throws Exception {
        var accounts = mock(WalletAccounts.class);
        var player = mock(Player.class);
        var id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id);
        var dialogs = mock(NpcDialog.class);
        var coins = IntStream.range(0,6)
                .mapToObj(i -> new Coin("id" + i, "1", "通貨" + i, "G", 1, 1, 0, 0, i)).toList();
        when(accounts.selected(id)).thenReturn(new WalletAccounts.Selection(coins.getFirst(), 10));
        when(accounts.choices(id)).thenReturn(coins);
        var menu = new WalletMenu(mock(Plugin.class), accounts, dialogs);
        ArgumentCaptor<List<NpcDialog.Entry>> rows = ArgumentCaptor.captor();
        var order = inOrder(dialogs);
        menu.open(player);
        for (int choice : new int[]{5, 0, 3}) {
            order.verify(dialogs).show(eq(player), eq(NpcDialog.Screen.WALLET), anyString(), any(), isNull(),
                    rows.capture(), anyInt());
            rows.getValue().get(choice).action().run();
        }
        verify(accounts).selected(id);
        verify(accounts).choices(id);
        verify(accounts).select(id, "id5", 1000L);
        verifyNoMoreInteractions(accounts);
    }

    @Test void choosesOnSecondPageAndOnlySavesAfterAmountClick() throws Exception {
        var player = mock(Player.class);
        UUID owner = UUID.randomUUID();
        var server = mock(Server.class);
        var plugin = mock(Plugin.class);
        var scheduler = mock(BukkitScheduler.class);
        var inventory = mock(Inventory.class);
        var accounts = mock(WalletAccounts.class);
        var menu = new WalletMenu(plugin, accounts, null);
        when(player.getUniqueId()).thenReturn(owner);
        when(player.getServer()).thenReturn(server);
        when(plugin.getServer()).thenReturn(server);
        when(server.getScheduler()).thenReturn(scheduler);
        when(accounts.choices(owner)).thenReturn(IntStream.range(0, 46)
                .mapToObj(i -> new Coin("id" + i, "1", "通貨" + i, "G", 1, 1, 0, 0, i)).toList());
        when(server.createInventory(any(InventoryHolder.class), eq(54), any(Component.class))).thenAnswer(call -> {
            InventoryHolder holder = call.getArgument(0);
            when(inventory.getHolder()).thenReturn(holder);
            return inventory;
        });
        var icon = mock(ItemStack.class);
        when(inventory.getItem(anyInt())).thenReturn(icon);
        var click = mock(InventoryClickEvent.class);
        when(click.getInventory()).thenReturn(inventory);
        when(click.getWhoClicked()).thenReturn(player);
        when(click.isLeftClick()).thenReturn(true);
        when(click.getRawSlot()).thenReturn(53, 0, 11);
        try (var items = mockConstruction(ItemStack.class)) {
            menu.open(player);
            var drag = mock(InventoryDragEvent.class);
            when(drag.getInventory()).thenReturn(inventory);
            menu.drag(drag);
            verify(drag).setCancelled(true);
            menu.click(click);
            menu.click(click);
            verify(accounts, never()).select(any(), anyString(), anyLong());
            menu.click(click);
            verify(accounts).select(owner, "id45", 10L);
            verify(click, times(3)).setCancelled(true);
        }
    }
}
