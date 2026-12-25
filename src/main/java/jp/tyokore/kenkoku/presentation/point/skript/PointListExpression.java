package jp.tyokore.kenkoku.presentation.point.skript;

import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import java.sql.SQLException;
import jp.tyokore.kenkoku.application.point.PointListService;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;

/**
 * Nearby points as one string per point: {@code id|name|x|y|z|fee}.
 * The id is the argument of the teleport effect; the GUI script splits on |.
 */
public final class PointListExpression extends SimpleExpression<String> {
    private Expression<Player> player;
    private Expression<Number> radius;

    @SuppressWarnings("unchecked")
    @Override
    public boolean init(Expression<?>[] expressions, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
        player = (Expression<Player>) expressions[0];
        radius = (Expression<Number>) expressions[1];
        return true;
    }

    @Override
    protected String[] get(Event event) {
        Player target = player.getSingle(event);
        Number range = radius.getSingle(event);
        if (target == null || range == null) return new String[0];
        // The NPC's option carries the radius, base fee, rate and rank step.
        var option = jp.tyokore.kenkoku.presentation.point.TeleportContext.peek(target.getUniqueId())
                .map(jp.tyokore.kenkoku.presentation.point.TeleportContext.Context::option)
                .orElse(jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Option.EMPTY);
        try {
            return entries(KenkokuSkriptAddon.service(), target, range.doubleValue(), option);
        } catch (SQLException e) {
            java.util.logging.Logger.getLogger(PointListExpression.class.getName()).log(
                    java.util.logging.Level.WARNING, "Skript database operation failed", e);
            return new String[0];
        }
    }

    static String[] entries(PointListService service, Player player, double radius) throws SQLException {
        return entries(service, player, radius, jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Option.EMPTY);
    }

    static String[] entries(PointListService service, Player player, double radius,
            jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Option option) throws SQLException {
        return service.list(player, radius, option).stream()
                .map(entry -> entry.id() + "|" + entry.name() + "|" + entry.x() + "|" + entry.y() + "|"
                        + entry.z() + "|" + entry.fee())
                .toArray(String[]::new);
    }

    @Override
    public boolean isSingle() {
        return false;
    }

    @Override
    public Class<? extends String> getReturnType() {
        return String.class;
    }

    @Override
    public String toString(Event event, boolean debug) {
        return "nearby point entries of " + player + " within " + radius;
    }
}
