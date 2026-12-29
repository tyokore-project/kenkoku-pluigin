package jp.tyokore.kenkoku.presentation.trade.skript;

import jp.tyokore.kenkoku.presentation.command.GameError;
import ch.njol.skript.lang.Effect;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.util.Kleenean;
import java.util.UUID;
import jp.tyokore.kenkoku.application.trade.TradeRequest;
import jp.tyokore.kenkoku.application.trade.TradeService;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;

/** Runs one stored trade through the shared dispatcher instead of reimplementing settlement. */
public final class ExecuteTradeEffect extends Effect {
    private Expression<Number> tradeId;
    private Expression<Number> npcId;
    private Expression<String> entity;
    private Expression<Player> player;

    @SuppressWarnings("unchecked")
    @Override
    public boolean init(Expression<?>[] expressions, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
        tradeId = (Expression<Number>) expressions[0];
        npcId = (Expression<Number>) expressions[1];
        entity = (Expression<String>) expressions[2];
        player = (Expression<Player>) expressions[3];
        return true;
    }

    @Override
    protected void execute(Event event) {
        Number trade = tradeId.getSingle(event);
        Number npc = npcId.getSingle(event);
        String entityText = entity.getSingle(event);
        Player target = player.getSingle(event);
        if (trade == null || npc == null || entityText == null || target == null) return;
        try {
            UUID entityId = UUID.fromString(entityText);
            var result = TradeSkript.dispatcher().run(
                    new TradeRequest(target, entityId, npc.intValue(), trade.intValue()));
            TradeSkript.recordResult(target.getUniqueId(), result.name());
        } catch (IllegalArgumentException e) {
            TradeSkript.recordResult(target.getUniqueId(), TradeService.Result.EXECUTION_ERROR.name());
            target.sendMessage(GameError.component("取引を実行できませんでした。"));
        }
    }

    @Override
    public String toString(Event event, boolean debug) {
        return "execute trade " + tradeId + " at npc " + npcId + " for " + player;
    }
}
