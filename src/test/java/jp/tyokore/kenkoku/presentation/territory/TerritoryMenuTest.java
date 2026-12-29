package jp.tyokore.kenkoku.presentation.territory;

import java.util.UUID;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import jp.tyokore.kenkoku.infrastructure.territory.Territories;
import jp.tyokore.kenkoku.infrastructure.territory.GuestRepository;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;

class TerritoryMenuTest {
    private final JavaPlugin plugin = mock(JavaPlugin.class);
    private final Player player = mock(Player.class);
    private final PlayerInventory bag = mock(PlayerInventory.class);
    private final UUID actor = UUID.randomUUID();
    private final ItemStack item = mock(ItemStack.class);

    TerritoryMenuTest() {
        when(plugin.getLogger()).thenReturn(mock(Logger.class));
        when(player.getUniqueId()).thenReturn(actor);
        when(player.isOnline()).thenReturn(true);
        when(player.getInventory()).thenReturn(bag);
        when(bag.getItemInMainHand()).thenReturn(item);
    }

    @Test void recheckPlotItemAndNeverRetryPayment() throws Exception {
        var lands = mock(Territories.class);
        var menu = new TerritoryMenu(plugin, lands, 10000);
        World world = mock(World.class);
        when(world.getName()).thenReturn("w");
        when(world.getKey()).thenReturn(NamespacedKey.minecraft("overworld"));
        var plot = new Territories.Plot("w", "minecraft:overworld", 0, 0);
        var choice = new TerritoryMenu.Choice(null, 1, plot, false);
        when(player.getLocation()).thenReturn(new Location(world, 16, 64, 0), new Location(world, 0, 64, 0));
        try (var ids = mockStatic(ItemIdentity.class)) {
            menu.confirm(player, choice);
            menu.confirm(player, choice);
            verifyNoInteractions(lands);
            ids.when(() -> ItemIdentity.get(item)).thenReturn("territory_claim");
            when(lands.claim(actor, 1, plot, 10000)).thenThrow(new java.sql.SQLException());
            menu.confirm(player, choice);
            verify(lands).claim(actor, 1, plot, 10000);
            menu.confirm(player, new TerritoryMenu.Choice(null, 1, plot, true));
            verify(lands).release(actor, 1, plot);
        }
    }

    @Test void guestReturnsReservedTicketOnlyOnKnownFailure() throws Exception {
        var guests = mock(GuestRepository.class);
        var menu = new GuestMenu(plugin, guests, null);
        var guest = mock(Player.class);
        var invite = new GuestRepository.Invite(2, UUID.randomUUID(), actor, UUID.randomUUID());
        when(guest.getUniqueId()).thenReturn(invite.guest());
        when(bag.getSize()).thenReturn(1);
        when(bag.getItem(0)).thenReturn(item);
        when(item.getAmount()).thenReturn(2);
        var remaining = mock(ItemStack.class);
        when(item.clone()).thenReturn(remaining);
        try (var ids = mockStatic(ItemIdentity.class)) {
            menu.approve(guest, player, invite);
            verify(guests).cancel(invite);
            verify(guests, never()).accept(any());
            ids.when(() -> ItemIdentity.get(item)).thenReturn("guest_invitation");
            doThrow(new IllegalArgumentException("無効")).doNothing().when(guests).accept(invite);
            menu.approve(guest, player, invite);
            var order = inOrder(bag, guests);
            order.verify(bag).setItem(0, remaining);
            order.verify(guests).accept(invite);
            order.verify(bag).setItem(0, item);
            menu.approve(guest, player, invite);
            verify(remaining, times(2)).setAmount(1);
            verify(bag).setItem(0, item);
        }
    }

    @Test void uncertainApprovalHoldsTicketWithoutRetryOrCancellation() throws Exception {
        var guests = mock(GuestRepository.class);
        var guest = mock(Player.class);
        var invite = new GuestRepository.Invite(2, UUID.randomUUID(), actor, UUID.randomUUID());
        when(guest.getUniqueId()).thenReturn(invite.guest());
        when(bag.getSize()).thenReturn(1);
        when(bag.getItem(0)).thenReturn(item);
        when(item.getAmount()).thenReturn(1);
        doThrow(jp.tyokore.kenkoku.infrastructure.storage.JdbcStore.UncertainTransactionException.class)
                .when(guests).accept(invite);
        try (var ids = mockStatic(ItemIdentity.class)) {
            ids.when(() -> ItemIdentity.get(item)).thenReturn("guest_invitation");
            new GuestMenu(plugin, guests, null).approve(guest, player, invite);
            verify(bag).setItem(0, null);
            verify(bag, never()).setItem(0, item);
            verify(guests).accept(invite);
            verifyNoMoreInteractions(guests);
            verify(plugin.getLogger()).severe(contains(invite.token().toString()));
            verify(player).sendMessage("§c[エラー] §f招待券の処理結果が未確定です。再操作せず運営に連絡してください。");
            verify(guest).sendMessage("§c[エラー] §f処理結果を確認できません。再操作せず運営に連絡してください。");
        }
    }
}
