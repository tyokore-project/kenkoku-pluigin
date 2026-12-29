package jp.tyokore.kenkoku.presentation.currency;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.sql.SQLException;
import jp.tyokore.kenkoku.infrastructure.treasury.WalletAccounts;
import jp.tyokore.kenkoku.application.currency.WalletService;
import jp.tyokore.kenkoku.infrastructure.currency.WalletFactory;
import net.kyori.adventure.text.Component;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;

public final class WalletUseListener implements Listener {
    private final WalletService wallets;
    private final WalletAccounts accounts;
    private final WalletMenu menu;

    public WalletUseListener(WalletService wallets, WalletAccounts accounts, WalletMenu menu) {
        this.wallets = wallets;
        this.accounts = accounts;
        this.menu = menu;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick() || !WalletFactory.isWallet(event.getItem())) return;
        var player = event.getPlayer();
        event.setCancelled(true);
        try {
            if (player.isSneaking()) {
                menu.open(player);
                swing(event);
                return;
            }
            var selection = accounts.selected(player.getUniqueId());
            switch (wallets.withdraw(player, selection.amount(), selection.coin())) {
                case WITHDRAWN -> {
                    swing(event);
                    player.sendMessage(Component.text("紙幣を引き出しました"));
                }
                case INSUFFICIENT_BALANCE -> player.sendMessage(GameError.component("残高が不足しています。"));
                case SAVE_FAILED, DELIVERY_FAILED -> player.sendMessage(GameError.component("引き出しに失敗しました。運営に連絡してください。"));
                case PENDING_RECOVERY -> player.sendMessage(GameError.component("前回の紙幣処理が未確定のため実行できません。運営に連絡してください。"));
            }
        } catch (SQLException | IllegalArgumentException e) {
            player.sendMessage(GameError.component("引き出せません。しゃがんで財布を使用し、通貨を再設定してください。"));
        }
    }

    private static void swing(PlayerInteractEvent event) {
        if (event.getHand() == org.bukkit.inventory.EquipmentSlot.OFF_HAND) {
            event.getPlayer().swingOffHand();
        } else {
            event.getPlayer().swingMainHand();
        }
    }
}
