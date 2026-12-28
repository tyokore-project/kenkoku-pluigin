package jp.tyokore.kenkoku.presentation.territory;

import java.util.OptionalInt;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import jp.tyokore.kenkoku.infrastructure.territory.GuestRepository;
import net.kyori.adventure.text.Component;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GuestMenuTest {
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void missedPromptCanBeReopenedOnlyByRecipientUntilRevoked(boolean canPrompt) throws Exception {
        var plugin = mock(JavaPlugin.class);
        var server = mock(Server.class);
        var repo = mock(GuestRepository.class);
        var nationals = mock(NationalityRepository.class);
        var listener = new GuestMenu(plugin, repo, nationals);
        var sender = mock(Player.class);
        var guest = mock(Player.class);
        var event = mock(PlayerInteractEntityEvent.class);
        var bag = mock(PlayerInventory.class);
        var ticket = mock(ItemStack.class);
        var menu = mock(Inventory.class);
        var request = new GuestRepository.Invite(7, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        when(plugin.getServer()).thenReturn(server);
        when(server.createInventory(isNull(), eq(9), any(Component.class))).thenReturn(menu);
        when(event.getPlayer()).thenReturn(sender);
        when(event.getRightClicked()).thenReturn(guest);
        when(event.getHand()).thenReturn(EquipmentSlot.HAND);
        when(sender.getInventory()).thenReturn(bag);
        when(bag.getItemInMainHand()).thenReturn(ticket);
        when(guest.getUniqueId()).thenReturn(request.guest());
        when(sender.getUniqueId()).thenReturn(request.inviter());
        when(repo.countryName(7)).thenReturn("New Town");
        when(nationals.countryOf(request.inviter())).thenReturn(OptionalInt.of(7));
        when(repo.invite(7, request.guest(), request.inviter())).thenReturn(request);
        when(repo.isPending(request)).thenReturn(true, true, false);
        try (var identity = mockStatic(ItemIdentity.class); var buttons = mockStatic(GuestMenu.class)) {
            identity.when(() -> ItemIdentity.get(ticket)).thenReturn("guest_invitation");
            buttons.when(() -> GuestMenu.canPrompt(guest)).thenReturn(canPrompt);
            listener.invite(event);
            int attempts = canPrompt ? 1 : 0;
            verify(guest, times(attempts)).openInventory(menu);
            assertFalse(listener.reopen(sender, () -> {}));
            assertTrue(listener.reopen(guest, () -> {}));
            assertTrue(listener.reopen(guest, () -> {}));
            // The inviter leaves while the old menu is open, then issues a fresh invitation.
            var view = mock(InventoryView.class);
            when(guest.getOpenInventory()).thenReturn(view);
            var other = mock(Inventory.class);
            when(view.getTopInventory()).thenReturn(canPrompt ? menu : other);
            var replacement = mock(Inventory.class);
            when(server.createInventory(isNull(), eq(9), any(Component.class))).thenReturn(replacement);
            var fresh = new GuestRepository.Invite(7, request.guest(), request.inviter(), UUID.randomUUID());
            when(repo.invite(7, request.guest(), request.inviter())).thenReturn(fresh);
            when(repo.isPending(fresh)).thenReturn(true);
            listener.invite(event);
            var order = inOrder(guest, repo);
            order.verify(repo, times(3)).isPending(request);
            if (canPrompt) order.verify(guest).closeInventory();
            else verify(guest, never()).closeInventory();
            order.verify(repo).invite(7, request.guest(), request.inviter());
            assertTrue(listener.reopen(guest, () -> {}));
            verify(guest, times(attempts + 1)).openInventory(replacement);
            verify(guest, times(attempts + 2)).openInventory(menu);
            verify(repo, never()).cancel(any());
            verify(repo, never()).accept(any());
            verify(bag, never()).setItem(anyInt(), any());
        }
    }

    @org.junit.jupiter.api.Test void completesOnlyRevocableCountryAndResolvesMultipleWords() throws Exception {
        var repo = mock(GuestRepository.class);
        var actor = mock(Player.class);
        var id = UUID.randomUUID();
        var target = UUID.randomUUID();
        when(actor.getUniqueId()).thenReturn(id);
        when(repo.revocable(id)).thenReturn(java.util.List.of(new GuestRepository.Revocable(7, "New Town", target)));
        var menu = new GuestMenu(mock(JavaPlugin.class), repo, mock(NationalityRepository.class));
        assertEquals(java.util.List.of("revoke"), menu.onTabComplete(actor, null, "", new String[]{"re"}));
        assertEquals(java.util.List.of("Town"), menu.onTabComplete(actor, null, "", new String[]{"revoke", "New", "T"}));
        assertTrue(menu.onCommand(actor, null, "", new String[]{"revoke", "New", "Town", target.toString()}));
        verify(repo).revoke(7, target, id);
    }
}
