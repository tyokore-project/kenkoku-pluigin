package jp.tyokore.kenkoku.presentation.point;

import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import jp.tyokore.kenkoku.KenkokuPlugin;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointManager;

public class PtpCommand implements CommandExecutor {

    private final KenkokuPlugin plugin;
    private final TeleportPointManager pointManager;

    public PtpCommand(KenkokuPlugin plugin, TeleportPointManager pointManager) {
        this.plugin = plugin;
        this.pointManager = pointManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§cプレイヤーのみ実行できます");
            return true;
        }

        Player player = (Player) sender;

        if (args.length == 0) {
            sender.sendMessage("§c使い方: /ptp <ポイント名>");
            return true;
        }

        String pointName = args[0];
        TeleportPoint point = pointManager.getPoint(pointName);

        if (point == null) {
            sender.sendMessage("§cそのポイントは見つかりませんでした: " + pointName);
            return true;
        }

        // Teleport with cost check
        if (!pointManager.consumeTeleportCost(point, player)) {
            sender.sendMessage("§cテレポートの費用が不足しています");
            return true;
        }

        // Teleport
        Location pointLocation = pointManager.toLocation(point);
        player.teleport(pointLocation);
        sender.sendMessage("§a" + pointName + " にテレポートしました");

        return true;
    }
}
