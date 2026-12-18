package jp.tyokore.kenkoku.presentation.point;

import java.sql.SQLException;
import java.util.Objects;
import jp.tyokore.kenkoku.application.point.PointListService;
import jp.tyokore.kenkoku.application.point.TeleportService;
import org.bukkit.entity.Player;

/** Runs one selected point through the shared teleport path and reports the outcome. */
public final class PointSelection {
    private final PointListService points;

    public PointSelection(PointListService points) {
        this.points = Objects.requireNonNull(points);
    }

    public void select(Player player, int pointId) {
        try {
            player.sendMessage(PtpCommand.message(points.select(player, pointId), TeleportService.DEFAULT_FEE));
        } catch (SQLException e) {
            player.sendMessage("§cポイントの取得に失敗しました。");
        } catch (IllegalArgumentException e) {
            player.sendMessage("§c" + (e.getMessage() == null ? "そのポイントは選べません。" : e.getMessage()));
        }
    }
}
