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
        // The NPC's option decides whether the displayed fee uses distance pricing.
        boolean distancePricing = jp.tyokore.kenkoku.presentation.point.TeleportContext.peek(target.getUniqueId())
                .map(jp.tyokore.kenkoku.presentation.point.TeleportContext.Context::distancePricing)
                .orElse(true);
        try {
            return entries(KenkokuSkriptAddon.service(), target, range.doubleValue(), distancePricing);
        } catch (SQLException e) {
            return new String[0];
        }
    }

    static String[] entries(PointListService service, Player player, double radius) throws SQLException {
        return entries(service, player, radius, true);
    }

    static String[] entries(PointListService service, Player player, double radius, boolean distancePricing)
            throws SQLException {
        return service.list(player, radius, distancePricing).stream()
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
