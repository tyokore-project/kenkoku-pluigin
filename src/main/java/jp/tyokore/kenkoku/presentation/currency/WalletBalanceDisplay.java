package jp.tyokore.kenkoku.presentation.currency;

import java.sql.SQLException;
import jp.tyokore.kenkoku.infrastructure.treasury.WalletAccounts;
import jp.tyokore.kenkoku.infrastructure.currency.CurrencySettings;
import jp.tyokore.kenkoku.infrastructure.currency.WalletFactory;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Shows the balance in the action bar only while a wallet is held in either hand. */
public final class WalletBalanceDisplay {
    static boolean holdsWallet(boolean online, ItemStack mainHand, ItemStack offHand) {
        return online && (WalletFactory.isWallet(mainHand) || WalletFactory.isWallet(offHand));
    }

    public void tick(Player player, WalletAccounts accounts)
            throws SQLException {
        var inventory = player.getInventory();
        if (!holdsWallet(player.isOnline(), inventory.getItemInMainHand(), inventory.getItemInOffHand())) return;
        try {
            var selection = accounts.selected(player.getUniqueId());
            var coin = selection.coin();
            var currency = new CurrencySettings(coin.name(), coin.unit());
            String value = player.isSneaking() ? "引き出し額: " + currency.display(selection.amount())
                    : currency.balance(coin.balance());
            player.sendActionBar(Component.text(coin.name() + "　" + value));
        } catch (IllegalArgumentException unavailable) {
            player.sendActionBar(Component.text("しゃがんで財布を使用し、通貨を再設定してください。"));
        }
    }
}
