package jp.tyokore.kenkoku.presentation.currency;

import java.util.UUID;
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
    @Test void choosesOnSecondPageAndOnlySavesAfterAmountClick() throws Exception {
        var player = mock(Player.class);
        UUID owner = UUID.randomUUID();
        var server = mock(Server.class);
        var plugin = mock(Plugin.class);
        var scheduler = mock(BukkitScheduler.class);
        var inventory = mock(Inventory.class);
        var accounts = mock(WalletAccounts.class);
        var menu = new WalletMenu(plugin, accounts);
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
