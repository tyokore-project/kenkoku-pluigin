package jp.tyokore.kenkoku.presentation.item;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import jp.tyokore.kenkoku.infrastructure.item.ItemDelivery;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemFactory;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemRepository;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import jp.tyokore.kenkoku.presentation.command.CommandCompletions;
import jp.tyokore.kenkoku.presentation.command.PlayerTargets;

/** Gives original items by identifier, like the vanilla give command. */
public final class OriginalItemGiveCommand implements CommandExecutor, TabCompleter {
    public static final String PERMISSION = "kenkoku.item.admin";

    private final OriginalItemRepository items;
    private final OriginalItemFactory factory;

    public OriginalItemGiveCommand(OriginalItemRepository items, OriginalItemFactory factory) {
        this.items = items;
        this.factory = factory;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) return List.of();
        try {
            return switch (args.length) {
                case 1 -> CommandCompletions.onlinePlayers(sender, args[0]);
                case 2 -> identifiers(args[1]);
                default -> List.of();
            };
        } catch (SQLException e) {
            return List.of();
        }
    }

    private List<String> identifiers(String prefix) throws SQLException {
        var ids = new ArrayList<String>();
        for (var definition : items.all().definitions()) ids.add(definition.identifier());
        return CommandCompletions.filter(ids, prefix);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            sender.sendMessage(GameError.format("権限がありません。"));
            return true;
        }
        try {
            if (args.length < 2) throw new IllegalArgumentException();
            Player target = PlayerTargets.online(sender, args[0]);
            int amount = amount(args);
            var data = data(java.util.Arrays.copyOfRange(args, Math.min(3, args.length), args.length));
            var definition = items.find(args[1]).orElseThrow(
                    () -> new IllegalArgumentException("未登録のアイテム識別子です: " + args[1]));
            for (int i = 0; i < amount; i++) {
                ItemStack item;
                try {
                    item = factory.create(definition);
                } catch (IllegalArgumentException invalid) {
                    java.util.logging.Logger.getLogger(OriginalItemGiveCommand.class.getName())
                            .log(java.util.logging.Level.WARNING, "Cannot create custom item", invalid);
                    sender.sendMessage(GameError.format("アイテムを作成できません。定義を確認してください。"));
                    return true;
                }
                for (var entry : data.entrySet()) {
                    var meta = item.getItemMeta();
                    if (meta == null) throw new IllegalArgumentException("アイテムにデータを付与できません");
                    OriginalItemFactory.setData(meta.getPersistentDataContainer(), entry.getKey(), entry.getValue());
                    if (!item.setItemMeta(meta)) throw new IllegalArgumentException("アイテムがデータを拒否しました");
                }
                ItemDelivery.give(target, item);
            }
            sender.sendMessage("§a" + definition.displayName() + " を " + target.getName()
                    + " に " + amount + " 個付与しました。");
        } catch (IllegalArgumentException e) {
            sender.sendMessage(e.getMessage() == null
                    ? GameError.usage("/kitem give <プレイヤー> <識別子> [個数] [{キー=値,...} | データキー 値 ...]") : GameError.format(e.getMessage()));
        } catch (SQLException e) {
            sender.sendMessage(GameError.format("アイテム定義の取得に失敗しました。"));
        }
        return true;
    }

    private static int amount(String[] args) {
        if (args.length < 3) return 1;
        int amount;
        try {
            amount = Integer.parseInt(args[2]);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("個数は整数で指定してください: " + args[2], e);
        }
        if (amount < 1 || amount > 64) throw new IllegalArgumentException("個数は1〜64で指定してください");
        return amount;
    }

    /**
     * Custom data after the amount. A dict group {"key"="value", ...} sets
     * key/value pairs; a list group ["key", "value", ...] sets the same pairs
     * in order. Quotes are optional, and quoted text may contain spaces.
     */
    static LinkedHashMap<NamespacedKey, String> data(String[] args) {
        var data = new LinkedHashMap<NamespacedKey, String>();
        if (args.length == 0) return data;
        String rest = String.join(" ", args).trim();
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
        if (args.length % 2 != 0) throw new IllegalArgumentException();
        for (int i = 0; i < args.length; i += 2) data.put(key(args[i]), args[i + 1]);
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
