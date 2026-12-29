package jp.tyokore.kenkoku.presentation.command;

import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Resolves a command argument naming exactly one player, by selector, online name, or UUID. */
public final class PlayerTargets {
    private PlayerTargets() {}

    public static String displayName(UUID id) {
        var online = Bukkit.getPlayer(id);
        var profile = online != null ? online : Bukkit.getOfflinePlayer(id);
        String name = profile == null ? null : profile.getName();
        return name == null || name.isBlank() ? "名前不明" : name;
    }

    public static Player online(CommandSender sender, String arg) {
        if (arg != null && arg.startsWith("@")) return selector(sender, arg);
        if (arg != null) {
            Player player = Bukkit.getPlayerExact(arg);
            if (player != null) return player;
            UUID id = parseUuid(arg);
            if (id != null) {
                player = Bukkit.getPlayer(id);
                if (player != null) return player;
            }
        }
        throw notFound(arg);
    }

    /** Online-only variant for tab completion, so partial names never touch offline lookups. */
    public static UUID onlineUuid(CommandSender sender, String arg) {
        Player target = online(sender, arg);
        if (sender instanceof Player viewer && !viewer.canSee(target)) throw notFound(arg);
        return target.getUniqueId();
    }

    public static UUID uuid(CommandSender sender, String arg) {
        if (arg != null && arg.startsWith("@")) return selector(sender, arg).getUniqueId();
        UUID id = parseUuid(arg);
        if (id != null) return id;
        if (arg != null) {
            Player player = Bukkit.getPlayerExact(arg);
            if (player != null) return player.getUniqueId();
            var offline = Bukkit.getOfflinePlayer(arg);
            if (offline != null && offline.hasPlayedBefore()) return offline.getUniqueId();
        }
        throw notFound(arg);
    }

    private static Player selector(CommandSender sender, String arg) {
        List<Player> players;
        try {
            var entities = Bukkit.selectEntities(sender, arg);
            players = entities == null ? List.of() : entities.stream()
                    .filter(Player.class::isInstance)
                    .map(Player.class::cast)
                    .toList();
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("セレクタを解析できませんでした: " + arg);
        }
        if (players.isEmpty()) throw notFound(arg);
        if (players.size() > 1) throw new IllegalArgumentException("セレクタは1人だけ指定してください: " + arg);
        return players.get(0);
    }

    private static UUID parseUuid(String arg) {
        try {
            return UUID.fromString(arg);
        } catch (IllegalArgumentException | NullPointerException e) {
            return null;
        }
    }

    private static IllegalArgumentException notFound(String arg) {
        return new IllegalArgumentException(parseUuid(arg) == null ? "プレイヤーが見つかりません: " + arg : "プレイヤーが見つかりません。");
    }
}
