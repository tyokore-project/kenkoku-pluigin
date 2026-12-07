package jp.tyokore.kenkoku.presentation.point;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import jp.tyokore.kenkoku.KenkokuPlugin;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointManager;

public class PtsCommand implements CommandExecutor {

    private final KenkokuPlugin plugin;
    private final TeleportPointManager pointManager;

    public PtsCommand(KenkokuPlugin plugin, TeleportPointManager pointManager) {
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
            sender.sendMessage("§c使い方: /pts <ポイント名>");
            return true;
        }

        String pointName = args[0];
        
        // Check if point already exists
        if (pointManager.pointExists(pointName)) {
            sender.sendMessage("§cそのポイント名は既に使用されています: " + pointName);
            return true;
        }

        // Save point at player's location with null country (world default)
        Location loc = player.getLocation();
        TeleportPoint point = new TeleportPoint(
            pointName,
            loc.getX(),
            loc.getY(),
            loc.getZ(),
            loc.getWorld().getName(),
            null  // country is null (world/global)
        );

        pointManager.savePoint(point);
        sender.sendMessage("§aポイント '" + pointName + "' を保存しました");

        return true;
    }
}