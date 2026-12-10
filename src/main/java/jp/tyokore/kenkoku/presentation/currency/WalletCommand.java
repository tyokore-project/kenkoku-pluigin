package jp.tyokore.kenkoku.presentation.currency;

import jp.tyokore.kenkoku.infrastructure.currency.WalletFactory;
import jp.tyokore.kenkoku.infrastructure.item.ItemDelivery;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Gives the wallet item to an operator. */
public final class WalletCommand implements CommandExecutor {
    public static final String PERMISSION = "kenkoku.item.admin";

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            sender.sendMessage("§c権限がありません。");
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cプレイヤー専用コマンドです。");
            return true;
        }
        ItemDelivery.give(player, new WalletFactory().create());
        player.sendMessage("§aお財布を付与しました。");
        return true;
    }
}
