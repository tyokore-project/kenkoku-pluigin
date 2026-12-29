package jp.tyokore.kenkoku.presentation.point;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.sql.SQLException;
import java.util.Objects;
import jp.tyokore.kenkoku.application.point.PointListService;
import org.bukkit.entity.Player;

/** Runs one selected point through the shared teleport path and reports the outcome. */
public final class PointSelection {
    private final PointListService points;

    public PointSelection(PointListService points) {
        this.points = Objects.requireNonNull(points);
    }

    public void select(Player player, int pointId) {
        try {
            var selection = points.select(player, pointId);
            player.sendMessage(PtpCommand.message(selection.result(), selection.fee()));
        } catch (SQLException e) {
            player.sendMessage(GameError.format("ポイントの取得に失敗しました。"));
        } catch (IllegalArgumentException e) {
            player.sendMessage(GameError.format(e.getMessage() == null ? "そのポイントは選べません。" : e.getMessage()));
        }
    }
}
