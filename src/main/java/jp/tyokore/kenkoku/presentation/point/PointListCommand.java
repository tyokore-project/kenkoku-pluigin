package jp.tyokore.kenkoku.presentation.point;

import java.sql.SQLException;
import jp.tyokore.kenkoku.application.point.PointListService;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** Text list of nearby points; the chest GUI is a Skript script. */
public final class PointListCommand implements CommandExecutor, TabCompleter {
    public static final double DEFAULT_RADIUS = 50;

    private final PointListService service;

    public PointListCommand(PointListService service) {
        this.service = service;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        // Only an optional numeric radius; nothing to complete.
        return List.of();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cプレイヤーのみ実行できます");
            return true;
        }
        try {
            double radius = args.length == 1 ? Double.parseDouble(args[0]) : DEFAULT_RADIUS;
            var entries = service.list(player, radius);
            player.sendMessage("§a=== 近くのポイント ===");
            if (entries.isEmpty()) {
                player.sendMessage("§7ポイント: §aなし");
                return true;
            }
            for (var entry : entries) {
                player.sendMessage("§7[" + entry.id() + "] " + entry.name() + ": §a("
                        + (int) entry.x() + ", " + (int) entry.y() + ", " + (int) entry.z() + ") §7料金: §a"
                        + entry.fee());
            }
        } catch (NumberFormatException e) {
            player.sendMessage("§c使い方: /ptlist [半径]");
        } catch (SQLException e) {
            player.sendMessage("§cポイントの取得に失敗しました。");
        }
        return true;
    }
}
