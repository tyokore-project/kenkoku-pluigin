package jp.tyokore.kenkoku.presentation.point.skript;

import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import jp.tyokore.kenkoku.presentation.point.TeleportContext;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;

/** The teleport NPC context as {@code radius|baseFee|perBlock|rankStep}, or nothing outside an NPC command. */
public final class TeleportContextExpression extends SimpleExpression<String> {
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
        return TeleportContext.peek(target.getUniqueId())
                .map(context -> {
                    var option = context.option();
                    return new String[] {option.effectivePointRadius() + "|" + option.effectiveBaseFee()
                            + "|" + option.effectivePerBlock() + "|" + option.effectiveRankStep()};
                })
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
        return "teleport context of " + player;
    }
}
