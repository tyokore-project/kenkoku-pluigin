package jp.tyokore.kenkoku.presentation.currency;

import java.sql.SQLException;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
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

    public void tick(Player player, BalanceRepository balances, CurrencySettings currency, long withdrawAmount)
            throws SQLException {
        var inventory = player.getInventory();
        if (!holdsWallet(player.isOnline(), inventory.getItemInMainHand(), inventory.getItemInOffHand())) return;
        boolean sneaking = player.isSneaking();
        String balance = sneaking ? "" : currency.balance(balances.get(player.getUniqueId()));
        player.sendActionBar(Component.text(text(sneaking, balance, withdrawAmount)));
    }

    /** While sneaking the withdraw amount wins, because it is being adjusted then. */
    static String text(boolean sneaking, String balanceText, long withdrawAmount) {
        return sneaking ? "引き出し額: " + withdrawAmount : balanceText;
    }
}
