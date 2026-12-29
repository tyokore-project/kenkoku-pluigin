package jp.tyokore.kenkoku.presentation.trade.skript;

import java.util.List;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;
import jp.tyokore.kenkoku.infrastructure.currency.CurrencySettings;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TradeEntriesExpressionTest {
    private final CurrencySettings currency = new CurrencySettings("共通通貨", "G");

    @Test void formatsCostsWithCurrencyAndItems() {
        var terms = new TradeTerms(10, List.of(new ItemAmount("minecraft:diamond", 2)));
        assertEquals("10 G / minecraft:diamond x2", TradeEntriesExpression.cost(terms, currency));
    }

    @Test void formatsEmptyCostsAsADash() {
        assertEquals("-", TradeEntriesExpression.cost(new TradeTerms(0, List.of()), currency));
    }

    @Test void formatsRewardsWithCurrencyAndItems() {
        var trade = new TradeFileDefinition("クエスト", TradeFileDefinition.Type.QUEST,
                new TradeTerms(0, List.of()), 5, List.of(new ItemAmount("miner_potato", 1)), 3);
        assertEquals("5 G / miner_potato x1", TradeEntriesExpression.reward(trade, currency));
    }

    @Test void formatsEmptyRewardsAsADash() {
        var trade = new TradeFileDefinition("販売", TradeFileDefinition.Type.SELL,
                new TradeTerms(0, List.of()), 0, List.of(), null);
        assertEquals("-", TradeEntriesExpression.reward(trade, currency));
    }
}
