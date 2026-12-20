package jp.tyokore.kenkoku.presentation.point;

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
    private final jp.tyokore.kenkoku.application.point.TeleportPricing pricing;

    public PtpCommand(TeleportPointRepository points, TeleportService teleports,
            jp.tyokore.kenkoku.application.point.TeleportPricing pricing) {
        this.points = points;
        this.teleports = teleports;
        this.pricing = pricing;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        try {
            return switch (args.length) {
                case 1 -> CommandCompletions.filter(pointNames(), args[0]);
                // Fee and target are operator-only (see TeleportArguments).
                case 3 -> sender.hasPermission(TeleportArguments.PERMISSION)
                        ? CommandCompletions.onlinePlayers(args[2]) : List.of();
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
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cプレイヤーのみ実行できます");
            return true;
        }
        try {
            var parsed = TeleportArguments.parse(sender, args, points);
            Player target = player;
            if (parsed.target() != null) target = PlayerTargets.online(sender, parsed.target());
            var point = parsed.point().point();
            Location destination = location(point);
            // An operator-specified fee overrides the distance pricing.
            long fee = parsed.fee() != null ? parsed.fee() : pricing.fee(target.getLocation(), destination);
            sender.sendMessage(message(teleports.teleport(target, point, destination, fee), fee));
        } catch (IllegalArgumentException e) {
            sender.sendMessage("§c" + (e.getMessage() == null
                    ? "使い方: /ptp <ポイント名> [料金] [プレイヤー]" : e.getMessage()));
        } catch (SQLException e) {
            sender.sendMessage("§cポイントの取得に失敗しました。");
        }
        return true;
    }

    public static Location location(TeleportPoint point) {
        World world = Bukkit.getWorld(point.world());
        if (world == null) throw new IllegalArgumentException("ワールドが読み込まれていません: " + point.world());
        return new Location(world, point.x(), point.y(), point.z(), point.yaw(), point.pitch());
    }

    static String message(TeleportService.Result result, long fee) {
        return switch (result) {
            case TELEPORTED -> "§a移動しました。（料金 " + fee + "）";
            case INSUFFICIENT_BALANCE -> "§c残高が不足しています。";
            case WORLD_NOT_LOADED -> "§cワールドが読み込まれていません。";
            case DIMENSION_MISMATCH -> "§cポイントのディメンションが一致しません。";
            case INVALID_AMOUNT -> "§c料金が不正です。";
            case TELEPORT_REJECTED -> "§c移動できませんでした。";
            case UNCHARGED_MOVE -> "§e移動しましたが、課金できませんでした。運営に連絡してください。";
            case UNCERTAIN_CHARGE -> "§c移動しましたが、課金結果が不明です。運営に連絡してください。";
        };
    }
}
