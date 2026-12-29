package jp.tyokore.kenkoku.presentation.point;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository.StoredPoint;
import jp.tyokore.kenkoku.presentation.command.CommandCompletions;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** Operator management of teleport points: save or update by name, or remove. */
public final class PtsCommand implements CommandExecutor, TabCompleter {
    public static final String PERMISSION = "kenkoku.point.admin";

    private final TeleportPointRepository points;
    private final CountryRepository countries;
    private final Runnable closePointViews;

    public PtsCommand(TeleportPointRepository points, CountryRepository countries, Runnable closePointViews) {
        this.points = points;
        this.countries = countries;
        this.closePointViews = closePointViews;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) return List.of();
        try {
            if (args.length == 0) return List.of();
            if (args.length > 1 && args[0].equals("remove")) return CommandCompletions.words(pointNames(), args, 1);
            int fee = feeIndex(args);
            if (fee < args.length - 1) {
                var names = new ArrayList<String>();
                for (var country : countries.activeNames()) names.add(country.name());
                names.add("-");
                return CommandCompletions.words(names, args, fee + 1);
            }
            var candidates = new ArrayList<>(pointNames());
            candidates.add(0, "remove");
            if (args.length > 1 && args[args.length - 1].isEmpty()) candidates.add(String.join(" ", args) + "-");
            return CommandCompletions.words(candidates, args, 0);
        } catch (SQLException e) {
            return List.of();
        }
    }

    private List<String> pointNames() throws SQLException {
        var names = new ArrayList<String>();
        for (var stored : points.all()) names.add(TeleportArguments.label(stored.point().name()));
        return names;
    }

    private static int feeIndex(String[] args) {
        if (args[0].startsWith("「")) {
            int close = TeleportArguments.closingIndex(args);
            return close == -1 ? args.length : close + 1;
        }
        for (int i = 1; i < args.length; i++) {
            if (args[i].equals("-") || args[i].matches("[+-]?[0-9]+")) return i;
        }
        return args.length;
    }

    private String[] normalize(String[] args) throws SQLException {
        if (args.length < 2) return args;
        if (args[0].equals("remove"))
            return new String[]{"remove", TeleportArguments.unquote(String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)))};
        int fee = feeIndex(args);
        if (fee == args.length) throw new NumberFormatException();
        if (!args[0].startsWith("「")) {
            String input = String.join(" ", args) + " ";
            for (var stored : points.all()) {
                String candidate = stored.point().name();
                if (input.startsWith(candidate + " ") && candidate.split(" ", -1).length > fee) {
                    throw new IllegalArgumentException("ポイント名と料金を区別できません。補完の「」付きの名前を使ってください。");
                }
            }
        }
        String name = TeleportArguments.unquote(String.join(" ", java.util.Arrays.copyOf(args, fee)));
        if (fee == args.length - 1) return new String[]{name, args[fee]};
        return new String[]{name, args[fee], String.join(" ", java.util.Arrays.copyOfRange(args, fee + 1, args.length))};
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] input) {
        if (!sender.hasPermission(PERMISSION)) {
            sender.sendMessage(GameError.format("権限がありません。"));
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(GameError.format("ゲーム内で実行してください。"));
            return true;
        }
        try {
            var args = normalize(input);
            if (args.length < 1 || args.length > 3) throw new IllegalArgumentException();
            if (input[0].equals("remove")) {
                if (args.length != 2) throw new IllegalArgumentException();
                StoredPoint stored = points.find(args[1]).orElseThrow(
                        () -> new IllegalArgumentException("そのポイントは見つかりませんでした: " + args[1]));
                points.delete(stored.id());
                closePointViews.run();
                player.sendMessage("§aポイント '" + args[1] + "' を削除しました");
                return true;
            }
            if (args.length < 2) throw new IllegalArgumentException();
            if (args[0].isBlank()) throw new IllegalArgumentException("ポイント名を指定してください。");
            var existing = points.find(args[0]);
            // "-" keeps the saved fee; an omitted country keeps the saved country.
            long fee = args[1].equals("-") ? existing.map(stored -> stored.point().fee()).orElse(0L)
                    : Long.parseLong(args[1]);
            if (fee < 0) throw new IllegalArgumentException("料金は0以上の整数で指定してください。");
            Integer countryId;
            if (args.length == 3) {
                countryId = args[2].equals("-") ? null : resolveCountryId(args[2]);
            } else {
                countryId = existing.map(stored -> stored.point().countryId()).orElse(null);
            }
            Location location = player.getLocation();
            var point = new TeleportPoint(args[0], location.getWorld().getName(),
                    location.getWorld().getKey().toString(), location.getX(), location.getY(), location.getZ(),
                    location.getYaw(), location.getPitch(), countryId, fee);
            int id = existing.isPresent() ? existing.get().id() : points.nextId();
            points.save(id, point);
            // The open merchant screens show the old list; they reopen for the new one.
            closePointViews.run();
            player.sendMessage("§aポイント '" + args[0] + "' を保存しました (料金 " + fee + ")");
        } catch (NumberFormatException e) {
            player.sendMessage(GameError.format("料金と国は数値または名前で指定してください。"));
        } catch (IllegalArgumentException e) {
            player.sendMessage(e.getMessage() == null
                    ? GameError.usage("/pts <ポイント名> <料金|-> [国名|-] | /pts remove <ポイント名>") : GameError.format(e.getMessage()));
        } catch (SQLException e) {
            player.sendMessage(GameError.format("ポイントの保存に失敗しました。"));
        }
        return true;
    }

    private Integer resolveCountryId(String name) throws SQLException {
        for (var country : countries.activeNames()) {
            if (country.name().equals(name)) return country.id();
        }
        throw new IllegalArgumentException("国が見つかりません: " + name);
    }
}
