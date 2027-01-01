package jp.tyokore.kenkoku.presentation.country;

import jp.tyokore.kenkoku.domain.npc.NpcGuiType;
import jp.tyokore.kenkoku.infrastructure.country.CountryInvitationItem;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import jp.tyokore.kenkoku.infrastructure.npc.NpcGuiSettings;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiPredicate;
import static org.mockito.Mockito.*;

class CountryInvitationListenerTest {
    private final CountryMenu menu = mock(CountryMenu.class);
    private final Player player = mock(Player.class);

    @Test void opensTheSkriptGuiForNormalAndSkriptTypes() {
        for (NpcGuiType type : new NpcGuiType[] {NpcGuiType.NORMAL, NpcGuiType.SKRIPT}) {
            var event = interact(invitationItem());

            new CountryInvitationListener(settings(type), true, menu).onInteract(event);

            verify(event).setCancelled(true);
            verify(player).performCommand("kenkoku-country approvals");
            clearInvocations(player);
        }
    }

    @Test void originalOpensTheSharedMenu() {
        var event = interact(invitationItem());

        new CountryInvitationListener(settings(NpcGuiType.ORIGINAL), true, menu).onInteract(event);

        verify(player, never()).performCommand(anyString());
        verify(menu).inbox(player);
    }

    @Test void tellsThePlayerThatSkriptIsRequired() {
        var event = interact(invitationItem());

        new CountryInvitationListener(settings(NpcGuiType.NORMAL), false, menu).onInteract(event);

        verify(player, never()).performCommand(anyString());
        verify(player).sendMessage(any(Component.class));
    }

    @Test void ignoresOtherItems() {
        ItemStack plain = mock(ItemStack.class);
        when(plain.getType()).thenReturn(Material.PAPER);
        when(plain.hasItemMeta()).thenReturn(false);
        var event = interact(plain);

        new CountryInvitationListener(settings(NpcGuiType.NORMAL), true, menu).onInteract(event);

        verify(player, never()).performCommand(anyString());
        verify(event, never()).setCancelled(anyBoolean());
    }

    @Test void opensFromTheIdentifierEvenWithAnotherMaterial() {
        var event = interact(item(Material.STONE, CountryInvitationItem.IDENTIFIER));

        new CountryInvitationListener(settings(NpcGuiType.NORMAL), true, menu).onInteract(event);

        verify(event).setCancelled(true);
        verify(player).performCommand("kenkoku-country approvals");
    }

    @Test void ignoresTheConfiguredMaterialWithoutTheIdentifier() {
        var event = interact(item(Material.PAPER, null));

        new CountryInvitationListener(settings(NpcGuiType.NORMAL), true, menu).onInteract(event);

        verify(player, never()).performCommand(anyString());
        verify(event, never()).setCancelled(anyBoolean());
    }

    @Test void reopeningGuestPreventsDirectSkriptUntilRunnableIsInvoked() {
        var event = interact(invitationItem());
        AtomicReference<Runnable> reopen = new AtomicReference<>();
        @SuppressWarnings("unchecked")
        BiPredicate<Player, Runnable> reopenGuest = mock(BiPredicate.class);
        when(reopenGuest.test(eq(player), any(Runnable.class))).thenAnswer(invocation -> {
            reopen.set(invocation.getArgument(1));
            return true;
        });

        new CountryInvitationListener(settings(NpcGuiType.NORMAL), true, menu, reopenGuest).onInteract(event);

        verify(event).setCancelled(true);
        verify(reopenGuest).test(player, reopen.get());
        verify(player, never()).performCommand(anyString());

        reopen.get().run();

        verify(player).performCommand("kenkoku-country approvals");
    }

    @Test void callbackRunnableHonorsOriginalAndSkriptChecks() {
        AtomicReference<Runnable> reopen = new AtomicReference<>();
        @SuppressWarnings("unchecked")
        BiPredicate<Player, Runnable> reopenGuest = mock(BiPredicate.class);
        when(reopenGuest.test(eq(player), any(Runnable.class))).thenAnswer(invocation -> {
            reopen.set(invocation.getArgument(1));
            return true;
        });

        new CountryInvitationListener(settings(NpcGuiType.ORIGINAL), true, menu, reopenGuest)
                .onInteract(interact(invitationItem()));
        reopen.get().run();

        verify(player, never()).performCommand(anyString());
        verify(menu).inbox(player);
    }

    @Test void falseFromCallbackOpensCountryDirectly() {
        @SuppressWarnings("unchecked")
        BiPredicate<Player, Runnable> reopenGuest = mock(BiPredicate.class);
        when(reopenGuest.test(eq(player), any(Runnable.class))).thenReturn(false);
        var event = interact(invitationItem());

        new CountryInvitationListener(settings(NpcGuiType.NORMAL), true, menu, reopenGuest).onInteract(event);

        verify(event).setCancelled(true);
        verify(reopenGuest).test(eq(player), any(Runnable.class));
        verify(player).performCommand("kenkoku-country approvals");
    }

    private static NpcGuiSettings settings(NpcGuiType type) {
        return new NpcGuiSettings(type, "command", "command");
    }

    private static ItemStack invitationItem() {
        return item(Material.PAPER, CountryInvitationItem.IDENTIFIER);
    }

    private static ItemStack item(Material material, String identifier) {
        ItemStack item = mock(ItemStack.class);
        when(item.getType()).thenReturn(material);
        when(item.hasItemMeta()).thenReturn(identifier != null);
        if (identifier != null) {
            ItemMeta meta = mock(ItemMeta.class);
            PersistentDataContainer data = mock(PersistentDataContainer.class);
            when(item.getItemMeta()).thenReturn(meta);
            when(meta.getPersistentDataContainer()).thenReturn(data);
            when(data.get(ItemIdentity.KEY, PersistentDataType.STRING)).thenReturn(identifier);
        }
        return item;
    }

    private PlayerInteractEvent interact(ItemStack item) {
        var event = mock(PlayerInteractEvent.class);
        when(event.getAction()).thenReturn(Action.RIGHT_CLICK_AIR);
        when(event.getHand()).thenReturn(org.bukkit.inventory.EquipmentSlot.HAND);
        when(event.getItem()).thenReturn(item);
        when(event.getPlayer()).thenReturn(player);
        return event;
    }
}
