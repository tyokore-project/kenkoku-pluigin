package jp.tyokore.kenkoku.presentation.point;

import java.sql.SQLException;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository.StoredPoint;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Operator management of teleport points: save or update by name, or remove. */
public final class PtsCommand implements CommandExecutor {
    public static final String PERMISSION = "kenkoku.point.admin";

    private final TeleportPointRepository points;

    public PtsCommand(TeleportPointRepository points) {
        this.points = points;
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
            Integer countryId = args.length == 2 ? Integer.parseInt(args[1]) : null;
            Location location = player.getLocation();
            var point = new TeleportPoint(args[0], location.getWorld().getName(),
                    location.getWorld().getKey().toString(), location.getX(), location.getY(), location.getZ(),
                    location.getYaw(), location.getPitch(), countryId);
            var existing = points.find(args[0]);
            int id = existing.isPresent() ? existing.get().id() : points.nextId();
            points.save(id, point);
            player.sendMessage("§aポイント '" + args[0] + "' を保存しました (ID " + id + ")");
        } catch (IllegalArgumentException e) {
            player.sendMessage("§c" + (e.getMessage() == null
                    ? "使い方: /pts <ポイント名> [国ID] | /pts remove <ポイント名>" : e.getMessage()));
        } catch (SQLException e) {
            player.sendMessage("§cポイントの保存に失敗しました。");
        }
        return true;
    }
}
