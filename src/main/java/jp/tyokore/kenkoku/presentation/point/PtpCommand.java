package jp.tyokore.kenkoku.presentation.point;

import java.sql.SQLException;
import jp.tyokore.kenkoku.application.point.TeleportService;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class PtpCommand implements CommandExecutor {

    private final TeleportPointRepository points;
    private final TeleportService teleports;

    public PtpCommand(TeleportPointRepository points, TeleportService teleports) {
        this.points = points;
        this.teleports = teleports;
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
            if (parsed.target() != null) {
                target = Bukkit.getPlayerExact(parsed.target());
                if (target == null) throw new IllegalArgumentException("対象プレイヤーがいません: " + parsed.target());
            }
            var point = parsed.point().point();
            sender.sendMessage(message(
                    teleports.teleport(target, point, location(point), parsed.fee()), parsed.fee()));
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
