package jp.tyokore.kenkoku.presentation.point;

import java.sql.SQLException;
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

    public PtpCommand(TeleportPointRepository points) {
        this.points = points;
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
            target.teleport(location(parsed.point().point()));
            sender.sendMessage("§a" + parsed.point().point().name() + " にテレポートしました");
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
}
