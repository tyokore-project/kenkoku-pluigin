package jp.tyokore.kenkoku.presentation.currency;

import jp.tyokore.kenkoku.infrastructure.treasury.WalletAccounts;
import jp.tyokore.kenkoku.infrastructure.treasury.Exchange.Coin;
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
    private final WalletAccounts accounts = mock(WalletAccounts.class);
    private final WalletMenu menu = mock(WalletMenu.class);
    private final WalletUseListener listener = new WalletUseListener(wallets, accounts, menu);
    private final Coin coin = new Coin("G", null, "共通通貨", "G", 1, 1, 0, 0, 12);

    @org.junit.jupiter.api.BeforeEach void setup() throws Exception {
        when(accounts.selected(any())).thenReturn(new WalletAccounts.Selection(coin, 1));
    }

    @Test void ignoresOtherItems() {
        listener.onInteract(interact(mock(Player.class), mock(ItemStack.class), EquipmentSlot.HAND));
        verifyNoInteractions(wallets, menu);
    }

    @Test void sneakingWalletUseSwingsTheMainHand() throws Exception {
        var viewer = mock(Player.class);
        when(viewer.isSneaking()).thenReturn(true);

        listener.onInteract(interact(viewer, wallet(), EquipmentSlot.HAND));

        verify(menu).open(viewer);
        verifyNoInteractions(wallets);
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

    @Test void withdrawingSwingsTheMainHand() throws Exception {
        var viewer = mock(Player.class);
        when(wallets.withdraw(viewer, 1L, coin)).thenReturn(WithdrawResult.WITHDRAWN);

        listener.onInteract(interact(viewer, wallet(), EquipmentSlot.HAND));

        verify(viewer).swingMainHand();
        verify(viewer, never()).swingOffHand();
    }

    @Test void failedWithdrawalSwingsNeitherHand() {
        for (var result : WithdrawResult.values()) {
            if (result == WithdrawResult.WITHDRAWN) continue;
            for (var hand : java.util.List.of(EquipmentSlot.HAND, EquipmentSlot.OFF_HAND)) {
                var viewer = mock(Player.class);
                when(wallets.withdraw(viewer, 1L, coin)).thenReturn(result);

                listener.onInteract(interact(viewer, wallet(), hand));

                verify(viewer, never()).swingMainHand();
                verify(viewer, never()).swingOffHand();
            }
        }
    }

    @Test void exceptionalWithdrawalSwingsNeitherHand() {
        var viewer = mock(Player.class);
        when(wallets.withdraw(viewer, 1L, coin)).thenThrow(new IllegalArgumentException());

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
