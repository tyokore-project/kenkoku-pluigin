package jp.tyokore.kenkoku.presentation.point;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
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

    public PtsCommand(TeleportPointRepository points) {
        this.points = points;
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
                // Arg 2 is a free-text new point name, or a numeric country ID: no completion.
                case 2 -> args[0].equals("remove") ? CommandCompletions.filter(pointNames(), args[1]) : List.of();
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
                player.sendMessage("§aポイント '" + args[1] + "' を削除しました");
                return true;
            }
            var existing = points.find(args[0]);
            // "-" clears the country; omitted arguments keep the saved values.
            Integer countryId = args.length >= 2
                    ? (args[1].equals("-") ? null : Integer.parseInt(args[1]))
                    : existing.map(stored -> stored.point().countryId()).orElse(null);
            long fee = args.length >= 3 ? Long.parseLong(args[2])
                    : existing.map(stored -> stored.point().fee()).orElse(0L);
            Location location = player.getLocation();
            var point = new TeleportPoint(args[0], location.getWorld().getName(),
                    location.getWorld().getKey().toString(), location.getX(), location.getY(), location.getZ(),
                    location.getYaw(), location.getPitch(), countryId, fee);
            int id = existing.isPresent() ? existing.get().id() : points.nextId();
            points.save(id, point);
            player.sendMessage("§aポイント '" + args[0] + "' を保存しました (ID " + id + ", 料金 " + fee + ")");
        } catch (IllegalArgumentException e) {
            player.sendMessage("§c" + (e.getMessage() == null
                    ? "使い方: /pts <ポイント名> [国ID|-] [料金] | /pts remove <ポイント名>" : e.getMessage()));
        } catch (SQLException e) {
            player.sendMessage("§cポイントの保存に失敗しました。");
        }
        return true;
    }
}
