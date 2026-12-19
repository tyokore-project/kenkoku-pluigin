package jp.tyokore.kenkoku.presentation.trade.skript;

import ch.njol.skript.Skript;
import ch.njol.skript.lang.ExpressionType;
import jp.tyokore.kenkoku.infrastructure.currency.CurrencySettings;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.presentation.trade.TradeEventDispatcher;

/**
 * Registers the Skript elements of the trade chest GUI. Skript is optional:
 * these classes are only touched when it is installed.
 */
public final class TradeSkript {
    private static NpcDefinitionRepository definitions;
    private static TradeEventDispatcher dispatcher;
    private static CurrencySettings currency;

    private TradeSkript() {}

    public static void register(NpcDefinitionRepository npcDefinitions, TradeEventDispatcher tradeDispatcher,
            CurrencySettings currencySettings) {
        definitions = npcDefinitions;
        dispatcher = tradeDispatcher;
        currency = currencySettings;
        Skript.registerExpression(TradeEntriesExpression.class, String.class, ExpressionType.SIMPLE,
                "trade entries of npc %number%");
        Skript.registerExpression(TradeContextExpression.class, String.class, ExpressionType.SIMPLE,
                "trade context of %player%");
        Skript.registerEffect(ExecuteTradeEffect.class,
                "[kenkoku] execute trade %number% at npc %number% with entity %string% for %player%");
    }

    static NpcDefinitionRepository definitions() {
        require();
        return definitions;
    }

    static TradeEventDispatcher dispatcher() {
        require();
        return dispatcher;
    }

    static CurrencySettings currency() {
        require();
        return currency;
    }

    private static void require() {
        if (definitions == null) throw new IllegalStateException("Skript integration is not installed");
    }
}
