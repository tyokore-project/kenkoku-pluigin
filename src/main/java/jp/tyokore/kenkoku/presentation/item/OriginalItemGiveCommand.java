package jp.tyokore.kenkoku.presentation.item;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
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
            if (args.length < 1) throw new IllegalArgumentException();
            int amount = args.length >= 2 ? Integer.parseInt(args[1]) : 1;
            if (amount < 1 || amount > 64) throw new IllegalArgumentException();
            var data = data(args);
            var definition = items.find(args[0]).orElseThrow(
                    () -> new IllegalArgumentException("未登録のアイテム識別子です: " + args[0]));
            for (int i = 0; i < amount; i++) {
                ItemStack item = factory.create(definition);
                for (var entry : data.entrySet()) {
                    var meta = item.getItemMeta();
                    if (meta == null) throw new IllegalArgumentException("アイテムにデータを付与できません");
                    OriginalItemFactory.setData(meta.getPersistentDataContainer(), entry.getKey(), entry.getValue());
                    if (!item.setItemMeta(meta)) throw new IllegalArgumentException("アイテムがデータを拒否しました");
                }
                ItemDelivery.give(player, item);
            }
            player.sendMessage("§a" + definition.displayName() + " を " + amount + " 個付与しました。");
        } catch (IllegalArgumentException e) {
            player.sendMessage("§c" + (e.getMessage() == null
                    ? "使い方: /kgive <識別子> [個数] [{キー=値,...} | データキー 値 ...]" : e.getMessage()));
        } catch (SQLException e) {
            player.sendMessage("§cアイテム定義の取得に失敗しました。");
        }
        return true;
    }

    /**
     * Custom data after the amount: either one bracketed group such as
     * {kenkoku:id=integer:5,kenkoku:name=text} (a list [..] works too), or flat
     * key value pairs.
     */
    static LinkedHashMap<NamespacedKey, String> data(String[] args) {
        var data = new LinkedHashMap<NamespacedKey, String>();
        if (args.length <= 2) return data;
        String rest = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length)).trim();
        if (rest.isEmpty()) return data;
        if (rest.startsWith("{") || rest.startsWith("[")) {
            char close = rest.charAt(0) == '{' ? '}' : ']';
            if (rest.charAt(rest.length() - 1) != close) {
                throw new IllegalArgumentException("括弧が閉じていません");
            }
            String body = rest.substring(1, rest.length() - 1).trim();
            if (body.isEmpty()) return data;
            for (String entry : body.split(",")) {
                int split = entry.indexOf('=');
                if (split <= 0) throw new IllegalArgumentException("キー=値 の形式で書いてください: " + entry);
                data.put(key(entry.substring(0, split)), entry.substring(split + 1).trim());
            }
            return data;
        }
        if ((args.length - 2) % 2 != 0) throw new IllegalArgumentException();
        for (int i = 2; i < args.length; i += 2) data.put(key(args[i]), args[i + 1]);
        return data;
    }

    private static NamespacedKey key(String name) {
        NamespacedKey key = NamespacedKey.fromString(name.trim());
        if (key == null) throw new IllegalArgumentException("不正なデータキーです: " + name);
        return key;
    }
}
