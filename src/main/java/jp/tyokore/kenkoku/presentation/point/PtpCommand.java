package jp.tyokore.kenkoku.presentation.point;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import jp.tyokore.kenkoku.application.point.TeleportService;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository;
import jp.tyokore.kenkoku.presentation.command.CommandCompletions;
import jp.tyokore.kenkoku.presentation.command.PlayerTargets;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class PtpCommand implements CommandExecutor, TabCompleter {

    private final TeleportPointRepository points;
    private final TeleportService teleports;

    public PtpCommand(TeleportPointRepository points, TeleportService teleports) {
        this.points = points;
        this.teleports = teleports;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        try {
            if (args.length == 0) return List.of();
            var points = pointNames();
            var result = new ArrayList<>(CommandCompletions.words(points, args, 0));
            int last = args.length - 1;
            if (last > 0 && sender.hasPermission(TeleportArguments.PERMISSION)
                    && points.contains(String.join(" ", java.util.Arrays.copyOf(args, last)))) {
                result.addAll(CommandCompletions.onlinePlayers(sender, args[last]));
            }
            return result;
        } catch (SQLException e) {
            return List.of();
        }
    }

    private List<String> pointNames() throws SQLException {
        var names = new ArrayList<String>();
        for (var stored : points.all()) names.add(TeleportArguments.label(stored.point().name()));
        return names;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(GameError.format("ゲーム内で実行してください。"));
            return true;
        }
        try {
            var parsed = TeleportArguments.parse(sender, args, points);
            Player target = player;
            if (parsed.target() != null) target = PlayerTargets.online(sender, parsed.target());
            var point = parsed.point().point();
            Location destination = location(point);
            // An operator-specified fee overrides the distance pricing.
            long fee = parsed.fee() != null ? parsed.fee()
                    : jp.tyokore.kenkoku.application.point.TeleportPricing.DEFAULT
                            .fee(target.getLocation(), destination, 1, point.fee());
            var result = parsed.fee() != null || point.fee() == 0
                    ? teleports.teleport(target, point, destination, fee)
                    : teleports.teleport(target, point, destination, fee, point.fee());
            sender.sendMessage(message(result, fee));
        } catch (NumberFormatException invalid) {
            sender.sendMessage(GameError.format("料金は整数で指定してください。"));
        } catch (IllegalArgumentException e) {
            sender.sendMessage(e.getMessage() == null
                    ? GameError.usage("/ptp <ポイント名> [プレイヤー] [料金]") : GameError.format(e.getMessage()));
        } catch (SQLException e) {
            sender.sendMessage(GameError.format("ポイントの取得に失敗しました。"));
        }
        return true;
    }

    public static Location location(TeleportPoint point) {
        World world = Bukkit.getWorld(point.world());
        if (world == null) throw new IllegalArgumentException("ワールドが読み込まれていません: " + point.world());
        return new Location(world, point.x(), point.y(), point.z(), point.yaw(), point.pitch());
    }

    public static String message(TeleportService.Result result, long fee) {
        return switch (result) {
            case TELEPORTED -> "§a移動しました。（料金 " + fee + "）";
            case INSUFFICIENT_BALANCE -> GameError.format("残高が不足しています。");
            case WORLD_NOT_LOADED -> GameError.format("ワールドが読み込まれていません。");
            case DIMENSION_MISMATCH -> GameError.format("ポイントのディメンションが一致しません。");
            case INVALID_AMOUNT -> GameError.format("料金が不正です。");
            case TELEPORT_REJECTED -> GameError.format("移動できませんでした。");
            case UNCHARGED_MOVE -> GameError.format("移動しましたが、課金できませんでした。運営に連絡してください。");
            case UNCERTAIN_CHARGE -> GameError.format("移動しましたが、課金結果が不明です。運営に連絡してください。");
        };
    }
}
