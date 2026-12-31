package jp.tyokore.kenkoku.presentation.country;

import jp.tyokore.kenkoku.domain.npc.NpcGuiType;
import jp.tyokore.kenkoku.infrastructure.country.CountryManagementItem;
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
import static org.mockito.Mockito.*;

class CountryManagementListenerTest {
    private final CountryMenu menu = mock(CountryMenu.class);
    private final Player player = mock(Player.class);

    @Test void opensTheSkriptGuiForNormalAndSkriptTypes() {
        for (NpcGuiType type : new NpcGuiType[] {NpcGuiType.NORMAL, NpcGuiType.SKRIPT}) {
            var event = interact(managementItem());

            new CountryManagementListener(settings(type), true, menu).onInteract(event);

            verify(event).setCancelled(true);
            verify(player).performCommand("kenkoku-country king");
            clearInvocations(player);
        }
    }

    @Test void originalOpensTheSharedMenu() {
        var event = interact(managementItem());

        new CountryManagementListener(settings(NpcGuiType.ORIGINAL), true, menu).onInteract(event);

        verify(player, never()).performCommand(anyString());
        verify(menu).open(player);
    }

    @Test void ignoresOtherItems() {
        ItemStack plain = mock(ItemStack.class);
        when(plain.getType()).thenReturn(Material.PAPER);
        when(plain.hasItemMeta()).thenReturn(false);
        var event = interact(plain);

        new CountryManagementListener(settings(NpcGuiType.NORMAL), true, menu).onInteract(event);

        verify(player, never()).performCommand(anyString());
        verify(event, never()).setCancelled(anyBoolean());
    }

    @Test void opensFromTheIdentifierEvenWithAnotherMaterial() {
        var event = interact(item(Material.PAPER, CountryManagementItem.IDENTIFIER));

        new CountryManagementListener(settings(NpcGuiType.NORMAL), true, menu).onInteract(event);

        verify(event).setCancelled(true);
        verify(player).performCommand("kenkoku-country king");
    }

    @Test void ignoresTheConfiguredMaterialWithoutTheIdentifier() {
        var event = interact(item(Material.BOOK, null));

        new CountryManagementListener(settings(NpcGuiType.NORMAL), true, menu).onInteract(event);

        verify(player, never()).performCommand(anyString());
        verify(event, never()).setCancelled(anyBoolean());
    }

    private static NpcGuiSettings settings(NpcGuiType type) {
        return new NpcGuiSettings(type, "command", "command");
    }

    private static ItemStack managementItem() {
        return item(Material.BOOK, CountryManagementItem.IDENTIFIER);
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
