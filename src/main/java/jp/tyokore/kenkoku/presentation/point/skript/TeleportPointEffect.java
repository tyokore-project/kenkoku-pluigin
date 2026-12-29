package jp.tyokore.kenkoku.presentation.point.skript;

import jp.tyokore.kenkoku.presentation.command.GameError;
import ch.njol.skript.lang.Effect;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.util.Kleenean;
import java.sql.SQLException;
import jp.tyokore.kenkoku.application.point.PointListService;
import jp.tyokore.kenkoku.application.point.TeleportService;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;

/** Runs the shared teleport path so Skript never reimplements balance changes. */
public final class TeleportPointEffect extends Effect {
    private Expression<Player> player;
    private Expression<Number> pointId;

    @SuppressWarnings("unchecked")
    @Override
    public boolean init(Expression<?>[] expressions, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
        player = (Expression<Player>) expressions[0];
        pointId = (Expression<Number>) expressions[1];
        return true;
    }

    @Override
    protected void execute(Event event) {
        Player target = player.getSingle(event);
        Number id = pointId.getSingle(event);
        if (target == null || id == null) return;
        String outcome = teleport(KenkokuSkriptAddon.service(), target, id.intValue());
        if (!outcome.equals(TeleportService.Result.TELEPORTED.name())) {
            target.sendMessage(outcome.equals("ERROR") ? GameError.format("移動できませんでした。")
                    : jp.tyokore.kenkoku.presentation.point.PtpCommand.message(TeleportService.Result.valueOf(outcome), 0));
        }
    }

    /** Runs the shared path and reports its result name, or ERROR for rejected input. */
    static String teleport(PointListService service, Player player, int id) {
        try {
            return service.select(player, id).result().name();
        } catch (SQLException e) {
            java.util.logging.Logger.getLogger(TeleportPointEffect.class.getName()).log(
                    java.util.logging.Level.WARNING, "Skript database operation failed", e);
            return "ERROR";
        } catch (IllegalArgumentException e) {
            return "ERROR";
        }
    }

    @Override
    public String toString(Event event, boolean debug) {
        return "teleport " + player + " to point " + pointId;
    }
}
