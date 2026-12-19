package jp.tyokore.kenkoku.presentation.trade.skript;

import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import jp.tyokore.kenkoku.presentation.trade.TradeContext;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;

/**
 * The NPC context handed over by the trade listener as {@code npcId|entityUuid}.
 * It is consumed on read, so a command typed by a player returns nothing.
 */
public final class TradeContextExpression extends SimpleExpression<String> {
    private Expression<Player> player;

    @SuppressWarnings("unchecked")
    @Override
    public boolean init(Expression<?>[] expressions, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
        player = (Expression<Player>) expressions[0];
        return true;
    }

    @Override
    protected String[] get(Event event) {
        Player target = player.getSingle(event);
        if (target == null) return new String[0];
        return TradeContext.take(target.getUniqueId())
                .map(context -> new String[] {context.npcId() + "|" + context.entityId()})
                .orElse(new String[0]);
    }

    @Override
    public boolean isSingle() {
        return true;
    }

    @Override
    public Class<? extends String> getReturnType() {
        return String.class;
    }

    @Override
    public String toString(Event event, boolean debug) {
        return "trade context of " + player;
    }
}
