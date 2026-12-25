package jp.tyokore.kenkoku.presentation.currency;

import java.util.OptionalLong;
import java.util.UUID;
import jp.tyokore.kenkoku.application.currency.WalletService;
import jp.tyokore.kenkoku.application.currency.WalletService.WithdrawResult;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WalletAmountTest {
    private final WalletService wallets = mock(WalletService.class);
    private final WalletUseListener listener = new WalletUseListener(wallets);
    private final UUID player = UUID.randomUUID();

    @Test void resetsTheSelectedAmountOnQuit() {
        listener.use(player, wallet(), true);
        listener.use(player, wallet(), true);
        assertEquals(10, listener.amount(player));
        var quit = mock(org.bukkit.event.player.PlayerQuitEvent.class);
        var viewer = mock(Player.class);
        when(quit.getPlayer()).thenReturn(viewer);
        when(viewer.getUniqueId()).thenReturn(player);
        listener.onQuit(quit);
        assertEquals(1, listener.amount(player));
    }

    @Test void cyclesAllStagesAndWraps() {
        ItemStack wallet = wallet();
        for (long expected : WalletUseListener.AMOUNTS) {
            assertEquals(OptionalLong.of(expected), listener.use(player, wallet, true));
        }
        assertEquals(OptionalLong.of(1), listener.use(player, wallet, true));
        assertEquals(OptionalLong.of(1), listener.use(UUID.randomUUID(), wallet, true));
    }

    @Test void ignoresOtherItemsAndNormalUse() {
        ItemStack wallet = wallet();
        listener.use(player, wallet, true);

        assertTrue(listener.use(player, wallet, false).isEmpty());
        assertTrue(listener.use(player, mock(ItemStack.class), true).isEmpty());
        assertEquals(1, listener.amount(player));
    }

    @Test void sneakingWalletUseSwingsTheMainHand() {
        var viewer = mock(Player.class);
        when(viewer.isSneaking()).thenReturn(true);

        listener.onInteract(interact(viewer, wallet(), EquipmentSlot.HAND));

        verify(viewer).swingMainHand();
        verify(viewer, never()).swingOffHand();
    }

    @Test void sneakingWalletUseSwingsTheOffHand() {
        var viewer = mock(Player.class);
        when(viewer.isSneaking()).thenReturn(true);

        listener.onInteract(interact(viewer, wallet(), EquipmentSlot.OFF_HAND));

        verify(viewer).swingOffHand();
        verify(viewer, never()).swingMainHand();
    }

    @Test void withdrawingSwingsTheMainHand() {
        var viewer = mock(Player.class);
        when(wallets.withdraw(viewer, 1L)).thenReturn(WithdrawResult.WITHDRAWN);

        listener.onInteract(interact(viewer, wallet(), EquipmentSlot.HAND));

        verify(viewer).swingMainHand();
        verify(viewer, never()).swingOffHand();
    }

    @Test void failedWithdrawalSwingsNeitherHand() {
        for (var result : WithdrawResult.values()) {
            if (result == WithdrawResult.WITHDRAWN) continue;
            for (var hand : java.util.List.of(EquipmentSlot.HAND, EquipmentSlot.OFF_HAND)) {
                var viewer = mock(Player.class);
                when(wallets.withdraw(viewer, 1L)).thenReturn(result);

                listener.onInteract(interact(viewer, wallet(), hand));

                verify(viewer, never()).swingMainHand();
                verify(viewer, never()).swingOffHand();
            }
        }
    }

    @Test void exceptionalWithdrawalSwingsNeitherHand() {
        var viewer = mock(Player.class);
        when(wallets.withdraw(viewer, 1L)).thenThrow(new IllegalArgumentException());

        listener.onInteract(interact(viewer, wallet(), EquipmentSlot.HAND));

        verify(viewer, never()).swingMainHand();
        verify(viewer, never()).swingOffHand();
    }

    private static PlayerInteractEvent interact(Player player, ItemStack item, EquipmentSlot hand) {
        var event = mock(PlayerInteractEvent.class);
        when(event.getAction()).thenReturn(Action.RIGHT_CLICK_AIR);
        when(event.getPlayer()).thenReturn(player);
        when(event.getItem()).thenReturn(item);
        when(event.getHand()).thenReturn(hand);
        return event;
    }

    private static ItemStack wallet() {
        ItemStack item = mock(ItemStack.class);
        when(item.getType()).thenReturn(Material.LEATHER_HORSE_ARMOR);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        when(data.get(ItemIdentity.KEY, PersistentDataType.STRING)).thenReturn("wallet");
        return item;
    }
}
