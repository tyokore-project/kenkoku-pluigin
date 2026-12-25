package jp.tyokore.kenkoku.presentation.trade.skript;

import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import java.sql.SQLException;
import java.util.ArrayList;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;
import jp.tyokore.kenkoku.infrastructure.currency.CurrencySettings;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import org.bukkit.event.Event;

/**
 * Offers of an NPC as {@code tradeId|title|type|cost|reward|limit}, one string
 * per offer. The trade GUI script splits on |.
 */
public final class TradeEntriesExpression extends SimpleExpression<String> {
    private Expression<Number> npcId;

    @SuppressWarnings("unchecked")
    @Override
    public boolean init(Expression<?>[] expressions, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
        npcId = (Expression<Number>) expressions[0];
        return true;
    }

    @Override
    protected String[] get(Event event) {
        Number id = npcId.getSingle(event);
        if (id == null) return new String[0];
        try {
            return entries(TradeSkript.definitions(), TradeSkript.currency(), id.intValue());
        } catch (SQLException e) {
            java.util.logging.Logger.getLogger(TradeEntriesExpression.class.getName()).log(
                    java.util.logging.Level.WARNING, "Skript database operation failed", e);
            return new String[0];
        }
    }

    static String[] entries(NpcDefinitionRepository definitions, CurrencySettings currency, int npcId)
            throws SQLException {
        var npc = definitions.npcForDisplay(npcId).orElse(null);
        if (npc == null) return new String[0];
        var rows = new ArrayList<String>();
        for (var offer : npc.offers()) {
            var trade = offer.definition();
            if (trade == null) continue;
            rows.add(offer.tradeId() + "|" + trade.title().replace("|", "/") + "|" + type(trade.type()) + "|"
                    + cost(trade.costs(), currency) + "|" + reward(trade, currency) + "|"
                    + (trade.limit() == null ? "-" : trade.limit()) + "|" + offer.viewItemId());
        }
        return rows.toArray(String[]::new);
    }

    static String type(TradeFileDefinition.Type type) {
        return switch (type) {
            case QUEST -> "クエスト";
            case SELL -> "販売";
            case BUY -> "買取";
        };
    }

    static String cost(TradeTerms terms, CurrencySettings currency) {
        var parts = new ArrayList<String>();
        if (terms.currencyCost() > 0) parts.add(currency.display(terms.currencyCost()));
        for (var item : terms.items()) parts.add(item.key() + " x" + item.amount());
        return parts.isEmpty() ? "-" : String.join(" / ", parts);
    }

    static String reward(TradeFileDefinition trade, CurrencySettings currency) {
        var parts = new ArrayList<String>();
        if (trade.currencyReward() > 0) parts.add(currency.display(trade.currencyReward()));
        for (var item : trade.itemRewards()) parts.add(item.key() + " x" + item.amount());
        return parts.isEmpty() ? "-" : String.join(" / ", parts);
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
        return "trade entries of npc " + npcId;
    }
}
