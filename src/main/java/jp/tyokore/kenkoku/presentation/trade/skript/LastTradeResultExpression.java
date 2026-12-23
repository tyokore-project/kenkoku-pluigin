package jp.tyokore.kenkoku.presentation.trade.skript;

import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;

/**
 * The outcome of the player's most recent executed trade, as
 * {@code TradeService.Result.name()} ({@code SUCCESS}, {@code INSUFFICIENT_BALANCE}, ...).
 * The trade GUI script repeats a trade only while this is {@code SUCCESS}.
 */
public final class LastTradeResultExpression extends SimpleExpression<String> {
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
        String result = TradeSkript.lastResult(target.getUniqueId());
        return result == null ? new String[0] : new String[] {result};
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
        return "last trade result of " + player;
    }
}
