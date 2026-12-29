package jp.tyokore.kenkoku.presentation.point;

import jp.tyokore.kenkoku.presentation.command.GameError;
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
            sender.sendMessage(GameError.format("ゲーム内で実行してください。"));
            return true;
        }
        try {
            if (args.length > 2) throw new NumberFormatException();
            double radius = args.length >= 1 ? Double.parseDouble(args[0]) : DEFAULT_RADIUS;
            if (!Double.isFinite(radius)) throw new NumberFormatException();
            var rows = service.list(player, radius).stream().map(entry -> entry.name() + ": §a("
                    + (int) entry.x() + ", " + (int) entry.y() + ", " + (int) entry.z() + ") §7料金: §a"
                    + entry.fee()).toList();
            jp.tyokore.kenkoku.presentation.command.CommandList.page(player, "近くのポイント", rows,
                    args.length == 2 ? args[1] : "1", "/ptlist " + radius);
        } catch (NumberFormatException e) {
            player.sendMessage(GameError.usage("/ptlist [半径] [ページ]"));
        } catch (IllegalArgumentException e) {
            player.sendMessage(GameError.format(e.getMessage()));
        } catch (SQLException e) {
            player.sendMessage(GameError.format("ポイントの取得に失敗しました。"));
        }
        return true;
    }
}
