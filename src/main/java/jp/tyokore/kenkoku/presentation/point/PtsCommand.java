package jp.tyokore.kenkoku.presentation.point;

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
            return switch (args.length) {
                case 1 -> {
                    var candidates = new ArrayList<String>(pointNames());
                    candidates.add(0, "remove");
                    yield CommandCompletions.filter(candidates, args[0]);
                }
                // Arg 2 is a fee (free text) or the point name after remove.
                case 2 -> args[0].equals("remove") ? CommandCompletions.filter(pointNames(), args[1]) : List.of();
                // Arg 3 is a country name.
                case 3 -> args[0].equals("remove") ? List.of() : countryNames(args[2]);
                default -> List.of();
            };
        } catch (SQLException e) {
            return List.of();
        }
    }

    private List<String> pointNames() throws SQLException {
        var names = new ArrayList<String>();
        for (var stored : points.all()) names.add(stored.point().name());
        return names;
    }

    private List<String> countryNames(String prefix) throws SQLException {
        var names = new ArrayList<String>();
        for (var country : countries.activeNames()) names.add(country.name());
        return CommandCompletions.filter(names, prefix);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            sender.sendMessage("§c権限がありません。");
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cプレイヤーのみ実行できます");
            return true;
        }
        try {
            if (args.length < 1 || args.length > 3) throw new IllegalArgumentException();
            if (args[0].equals("remove")) {
                if (args.length != 2) throw new IllegalArgumentException();
                StoredPoint stored = points.find(args[1]).orElseThrow(
                        () -> new IllegalArgumentException("そのポイントは見つかりませんでした: " + args[1]));
                points.delete(stored.id());
                closePointViews.run();
                player.sendMessage("§aポイント '" + args[1] + "' を削除しました");
                return true;
            }
            if (args.length < 2) throw new IllegalArgumentException();
            var existing = points.find(args[0]);
            // "-" keeps the saved fee; an omitted country keeps the saved country.
            long fee = args[1].equals("-") ? existing.map(stored -> stored.point().fee()).orElse(0L)
                    : Long.parseLong(args[1]);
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
            player.sendMessage("§c料金と国は数値または名前で指定してください。");
        } catch (IllegalArgumentException e) {
            player.sendMessage("§c" + (e.getMessage() == null
                    ? "使い方: /pts <ポイント名> <料金|-> [国名|-] | /pts remove <ポイント名>" : e.getMessage()));
        } catch (SQLException e) {
            player.sendMessage("§cポイントの保存に失敗しました。");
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
