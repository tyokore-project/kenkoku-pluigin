package jp.tyokore.kenkoku.presentation.point;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.point.PlayerPoints;
import jp.tyokore.kenkoku.infrastructure.point.PlayerPoints.Result;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository.StoredPoint;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import jp.tyokore.kenkoku.presentation.command.CommandCompletions;
import jp.tyokore.kenkoku.presentation.command.CommandList;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/** Management of the caller's own teleport points. Registration is handled elsewhere. */
public final class MyPointCommand implements TabExecutor {
    private static final List<String> ACTIONS = List.of("list", "info", "move", "rename", "fee", "delete");
    private static final String USAGE = "/mypoint list [ページ] | /mypoint info <ポイント名>"
            + " | /mypoint move <ポイント名> | /mypoint rename <ポイント名> <新しい名前>"
            + " | /mypoint fee <ポイント名> <料金> | /mypoint delete <ポイント名>";

    private final PlayerPoints points;
    private final Runnable closePointViews;

    public MyPointCommand(PlayerPoints points, Runnable closePointViews) {
        this.points = points;
        this.closePointViews = closePointViews;
    }

    private record Resolved(StoredPoint point, String rest) {}

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player) || args.length == 0) return List.of();
        if (args.length == 1) return CommandCompletions.filter(ACTIONS, args[0]);
        if (!ACTIONS.contains(args[0])) return List.of();
        try {
            var owned = points.owned(player.getUniqueId());
            if (args[0].equals("list")) {
                if (args.length != 2) return List.of();
                int pages = Math.max(1, (owned.size() + 9) / 10);
                return CommandCompletions.filter(java.util.stream.IntStream.rangeClosed(1, pages)
                        .mapToObj(Integer::toString).toList(), args[1]);
            }
            var names = new ArrayList<String>();
            for (var stored : owned) {
                var name = TeleportArguments.label(stored.point().name());
                if (args[0].equals("fee") && args.length >= 3
                        && name.equals(String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length - 1)))) {
                    return CommandCompletions.filter(List.of("0", "100", "1000"), args[args.length - 1]);
                }
                names.add(name);
            }
            return CommandCompletions.words(names, args, 1);
        } catch (SQLException e) {
            return List.of();
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(GameError.format("ゲーム内で実行してください。"));
            return true;
        }
        boolean writing = false;
        try {
            if (args.length == 0) throw new IllegalArgumentException();
            UUID actor = player.getUniqueId();
            switch (args[0]) {
                case "list" -> {
                    if (args.length > 2) throw new IllegalArgumentException();
                    var rows = points.owned(actor).stream().map(stored -> {
                        var point = stored.point();
                        return point.name() + ": §a(" + (int) point.x() + ", " + (int) point.y() + ", "
                                + (int) point.z() + ") §7料金: §a" + point.fee();
                    }).toList();
                    CommandList.page(player, "自分のポイント", rows, args.length == 2 ? args[1] : "1", "/mypoint list");
                }
                case "info" -> {
                    var target = onlyPoint(points.owned(actor), args);
                    showInfo(player, target.point().point());
                }
                case "move" -> {
                    var target = onlyPoint(points.owned(actor), args).point();
                    TeleportPoint location = currentLocation(player, target.point());
                    writing = true;
                    apply(player, points.move(actor, target, location),
                            "§aポイント '" + target.point().name() + "' を移設しました");
                }
                case "rename" -> {
                    var resolved = resolve(points.owned(actor), requireRest(args), true);
                    String name = newName(resolved.rest());
                    writing = true;
                    apply(player, points.rename(actor, resolved.point(), name),
                            "§aポイント '" + resolved.point().point().name() + "' の名前を '" + name + "' に変更しました");
                }
                case "fee" -> {
                    var resolved = resolve(points.owned(actor), requireRest(args), true);
                    long fee = parseFee(resolved.rest());
                    writing = true;
                    apply(player, points.fee(actor, resolved.point(), fee),
                            "§aポイント '" + resolved.point().point().name() + "' の料金を " + fee + " に変更しました");
                }
                case "delete" -> {
                    var target = onlyPoint(points.owned(actor), args).point();
                    writing = true;
                    apply(player, points.delete(actor, target),
                            "§aポイント '" + target.point().name() + "' を削除しました");
                }
                default -> throw new IllegalArgumentException();
            }
        } catch (NumberFormatException e) {
            player.sendMessage(GameError.format("料金は0〜" + TeleportArguments.MAX_FEE + "の整数で指定してください。"));
        } catch (IllegalArgumentException e) {
            player.sendMessage(e.getMessage() == null ? GameError.usage(USAGE) : GameError.format(e.getMessage()));
        } catch (JdbcStore.UncertainTransactionException e) {
            player.sendMessage(GameError.format("処理結果が未確定です。再実行せず運営に確認してください。"));
        } catch (SQLException e) {
            player.sendMessage(GameError.format(writing
                    ? "ポイントの保存に失敗しました。運営に連絡してください。"
                    : "ポイントの取得に失敗しました。"));
        }
        return true;
    }

    /** Joins the arguments after the subcommand; info/move/delete take no trailing argument. */
    private static Resolved onlyPoint(List<StoredPoint> owned, String[] args) {
        var resolved = resolve(owned, requireRest(args));
        if (!resolved.rest().isBlank()) throw new IllegalArgumentException();
        return resolved;
    }

    private static String requireRest(String[] args) {
        if (args.length < 2) throw new IllegalArgumentException();
        return String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
    }

    private static Resolved resolve(List<StoredPoint> owned, String joined) {
        return resolve(owned, joined, false);
    }

    private static Resolved resolve(List<StoredPoint> owned, String joined, boolean restRequired) {
        if (joined.isBlank()) throw new IllegalArgumentException("ポイント名を指定してください。");
        if (joined.startsWith("「")) {
            int close = joined.indexOf('」');
            if (close < 0) throw new IllegalArgumentException();
            String name = joined.substring(1, close);
            if (name.isBlank()) throw new IllegalArgumentException("ポイント名を指定してください。");
            String rest = joined.substring(close + 1);
            if (rest.startsWith(" ")) rest = rest.substring(1);
            var matches = byName(owned, name);
            if (matches.isEmpty()) throw new IllegalArgumentException("そのポイントは見つかりません。");
            if (matches.size() > 1) throw new IllegalArgumentException("同名の候補があります。補完から選び直してください。");
            return new Resolved(matches.getFirst(), rest);
        }
        var candidates = prefixMatches(owned, joined, false);
        if (candidates.isEmpty()) candidates = prefixMatches(owned, joined, true);
        if (candidates.isEmpty()) throw new IllegalArgumentException("そのポイントは見つかりません: " + joined);
        // With a following argument, an unquoted name that is also a prefix of another
        // point cannot be told apart from that longer point; the quoted label can.
        if (restRequired && candidates.size() > 1) {
            throw new IllegalArgumentException("ポイント名と次の引数を区別できません。補完の「」付きの名前を使ってください。");
        }
        int longest = candidates.stream().mapToInt(s -> s.point().name().length()).max().orElseThrow();
        var best = candidates.stream().filter(s -> s.point().name().length() == longest).toList();
        if (best.size() > 1) throw new IllegalArgumentException("同名の候補があります。補完から選び直してください。");
        var target = best.getFirst();
        String rest = joined.substring(target.point().name().length());
        if (rest.startsWith(" ")) rest = rest.substring(1);
        return new Resolved(target, rest);
    }

    private static List<StoredPoint> prefixMatches(List<StoredPoint> owned, String joined, boolean ignoreCase) {
        var result = new ArrayList<StoredPoint>();
        for (var stored : owned) {
            String name = stored.point().name();
            boolean prefix = ignoreCase
                    ? joined.length() >= name.length() && joined.regionMatches(true, 0, name, 0, name.length())
                    : joined.startsWith(name);
            if (prefix && (joined.length() == name.length() || joined.charAt(name.length()) == ' ')) result.add(stored);
        }
        return result;
    }

    private static List<StoredPoint> byName(List<StoredPoint> owned, String name) {
        var exact = owned.stream().filter(s -> s.point().name().equals(name)).toList();
        return exact.isEmpty()
                ? owned.stream().filter(s -> s.point().name().equalsIgnoreCase(name)).toList() : exact;
    }

    private static void showInfo(Player player, TeleportPoint point) {
        player.sendMessage("§6ポイント " + point.name() + " の情報");
        player.sendMessage("§7- ワールド: §f" + point.world());
        player.sendMessage("§7- 座標: §f(" + (int) point.x() + ", " + (int) point.y() + ", " + (int) point.z() + ")");
        player.sendMessage("§7- 料金: §f" + point.fee());
    }

    private static TeleportPoint currentLocation(Player player, TeleportPoint existing) {
        Location location = player.getLocation();
        World world = location == null ? null : location.getWorld();
        if (world == null) throw new IllegalArgumentException("現在地を確認できませんでした。");
        return new TeleportPoint(existing.name(), world.getName(), world.getKey().toString(),
                location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch(),
                null, existing.fee());
    }

    private static String newName(String rest) {
        if (rest.isEmpty()) throw new IllegalArgumentException();
        String name = rest.strip();
        if (name.startsWith("「") && name.endsWith("」") && name.length() >= 2) {
            name = name.substring(1, name.length() - 1).strip();
        }
        if (name.isBlank()) throw new IllegalArgumentException("新しいポイント名を指定してください。");
        return name;
    }

    private static long parseFee(String rest) {
        if (rest.isBlank()) throw new IllegalArgumentException();
        long fee = Long.parseLong(rest.strip());
        if (fee < 0 || fee > TeleportArguments.MAX_FEE) {
            throw new IllegalArgumentException("料金は0〜" + TeleportArguments.MAX_FEE + "の範囲で指定してください。");
        }
        return fee;
    }

    private void apply(Player player, Result result, String success) {
        if (result == Result.OK) {
            closePointViews.run();
            player.sendMessage(success);
            return;
        }
        String reason = switch (result) {
            case DENIED -> "操作する権限がありません。";
            case TOO_CLOSE -> "他のポイントと近すぎます。50ブロック以上離れた場所で実行してください。";
            case DUPLICATE -> "同じ名前または場所のポイントが既にあります。";
            case LIMIT -> "ポイントの上限に達しています。";
            case INSUFFICIENT -> "残高が不足しています。";
            case INVALID -> "指定が不正です。";
            case OK -> "";
        };
        player.sendMessage(GameError.format(reason + "操作をキャンセルしました。"));
    }
}
