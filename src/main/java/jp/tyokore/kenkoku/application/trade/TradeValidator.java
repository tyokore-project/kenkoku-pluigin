package jp.tyokore.kenkoku.application.trade;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import jp.tyokore.kenkoku.domain.currency.AmountValidator;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;

public final class TradeValidator {
    public enum Result { READY, INSUFFICIENT_BALANCE, INSUFFICIENT_ITEMS }

    private TradeValidator() {}

    public static Result validate(TradeTerms terms, long balance, List<ItemAmount> available) {
        AmountValidator.requireNonNegative(balance);
        if (balance < terms.currencyCost()) return Result.INSUFFICIENT_BALANCE;
        var required = totals(terms.items());
        var stock = totals(available);
        for (var entry : required.entrySet()) {
            if (stock.getOrDefault(entry.getKey(), 0L) < entry.getValue()) return Result.INSUFFICIENT_ITEMS;
        }
        return Result.READY;
    }

    private static Map<String, Long> totals(List<ItemAmount> items) {
        var totals = new HashMap<String, Long>();
        for (ItemAmount item : items) totals.merge(item.key(), (long) item.amount(), Math::addExact);
        return totals;
    }
}
