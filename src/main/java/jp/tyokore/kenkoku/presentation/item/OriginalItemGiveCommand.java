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
     * Custom data after the amount. A dict group {"key"="value", ...} sets
     * key/value pairs; a list group ["key", "value", ...] sets the same pairs
     * in order. Quotes are optional, and quoted text may contain spaces.
     */
    static LinkedHashMap<NamespacedKey, String> data(String[] args) {
        var data = new LinkedHashMap<NamespacedKey, String>();
        if (args.length <= 2) return data;
        String rest = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length)).trim();
        if (rest.startsWith("{")) {
            for (String entry : split(group(rest, '}'))) {
                int split = separator(entry);
                if (split <= 0) throw new IllegalArgumentException("キー=値 の形式で書いてください: " + entry);
                data.put(key(unquote(entry.substring(0, split))), unquote(entry.substring(split + 1)));
            }
            return data;
        }
        if (rest.startsWith("[")) {
            var entries = split(group(rest, ']'));
            if (entries.stream().allMatch(entry -> separator(entry) > 0)) {
                // ["key"="value", ...]
                for (String entry : entries) {
                    int split = separator(entry);
                    data.put(key(unquote(entry.substring(0, split))), unquote(entry.substring(split + 1)));
                }
                return data;
            }
            // ["key", "value", ...]
            var values = entries.stream().map(OriginalItemGiveCommand::unquote).toList();
            if (values.size() % 2 != 0) throw new IllegalArgumentException("リストはキーと値の組で書いてください");
            for (int i = 0; i < values.size(); i += 2) data.put(key(values.get(i)), values.get(i + 1));
            return data;
        }
        if ((args.length - 2) % 2 != 0) throw new IllegalArgumentException();
        for (int i = 2; i < args.length; i += 2) data.put(key(args[i]), args[i + 1]);
        return data;
    }

    private static String group(String rest, char close) {
        if (rest.charAt(rest.length() - 1) != close) throw new IllegalArgumentException("括弧が閉じていません");
        return rest.substring(1, rest.length() - 1).trim();
    }

    private static java.util.List<String> split(String body) {
        var parts = new java.util.ArrayList<String>();
        var current = new StringBuilder();
        boolean quoted = false;
        for (char c : body.toCharArray()) {
            if (c == '"') quoted = !quoted;
            if (c == ',' && !quoted) {
                parts.add(current.toString().trim());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        if (quoted) throw new IllegalArgumentException("引用符が閉じていません");
        if (!current.toString().isBlank()) parts.add(current.toString().trim());
        return parts;
    }

    private static int separator(String entry) {
        boolean quoted = false;
        for (int i = 0; i < entry.length(); i++) {
            char c = entry.charAt(i);
            if (c == '"') quoted = !quoted;
            else if (c == '=' && !quoted) return i;
        }
        return -1;
    }

    private static String unquote(String token) {
        String value = token.trim();
        if (!value.startsWith("\"")) return value;
        if (value.length() < 2 || !value.endsWith("\"")) {
            throw new IllegalArgumentException("引用符が閉じていません: " + token);
        }
        return value.substring(1, value.length() - 1);
    }

    private static NamespacedKey key(String name) {
        NamespacedKey key = NamespacedKey.fromString(name.trim());
        if (key == null) throw new IllegalArgumentException("不正なデータキーです: " + name);
        return key;
    }
}
