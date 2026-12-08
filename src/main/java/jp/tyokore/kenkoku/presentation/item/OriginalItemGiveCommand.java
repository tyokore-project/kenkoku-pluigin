package jp.tyokore.kenkoku.presentation.item;

import java.sql.SQLException;
import jp.tyokore.kenkoku.infrastructure.item.ItemDelivery;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemFactory;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemRepository;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Gives original items by identifier, like the vanilla give command. */
public final class OriginalItemGiveCommand implements CommandExecutor {
    public static final String PERMISSION = "kenkoku.item.admin";

    private final OriginalItemRepository items;
    private final OriginalItemFactory factory;

    public OriginalItemGiveCommand(OriginalItemRepository items, OriginalItemFactory factory) {
        this.items = items;
        this.factory = factory;
    }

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
        try {
            if (args.length < 1 || args.length > 2) throw new IllegalArgumentException();
            int amount = args.length == 2 ? Integer.parseInt(args[1]) : 1;
            if (amount < 1 || amount > 64) throw new IllegalArgumentException();
            var definition = items.find(args[0]).orElseThrow(
                    () -> new IllegalArgumentException("未登録のアイテム識別子です: " + args[0]));
            for (int i = 0; i < amount; i++) ItemDelivery.give(player, factory.create(definition));
            player.sendMessage("§a" + definition.displayName() + " を " + amount + " 個付与しました。");
        } catch (IllegalArgumentException e) {
            player.sendMessage("§c" + (e.getMessage() == null ? "使い方: /kgive <識別子> [個数]" : e.getMessage()));
        } catch (SQLException e) {
            player.sendMessage("§cアイテム定義の取得に失敗しました。");
        }
        return true;
    }
}
