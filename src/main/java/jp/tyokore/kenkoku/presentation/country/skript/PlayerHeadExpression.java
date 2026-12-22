package jp.tyokore.kenkoku.presentation.country.skript;

import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import jp.tyokore.kenkoku.infrastructure.item.PlayerHeadFactory;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;

/** A player head item for a player name or UUID string, used by the king GUI. */
public final class PlayerHeadExpression extends SimpleExpression<ItemStack> {
    private Expression<String> player;

    @SuppressWarnings("unchecked")
    @Override
    public boolean init(Expression<?>[] expressions, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
        player = (Expression<String>) expressions[0];
        return true;
    }

    @Override
    protected ItemStack[] get(Event event) {
        String target = player.getSingle(event);
        return target == null ? new ItemStack[0] : new ItemStack[] {PlayerHeadFactory.head(target)};
    }

    @Override
    public boolean isSingle() {
        return true;
    }

    @Override
    public Class<? extends ItemStack> getReturnType() {
        return ItemStack.class;
    }

    @Override
    public String toString(Event event, boolean debug) {
        return "player head of " + player;
    }
}
