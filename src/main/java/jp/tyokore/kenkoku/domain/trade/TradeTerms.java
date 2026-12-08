package jp.tyokore.kenkoku.domain.trade;

import java.util.List;
import jp.tyokore.kenkoku.domain.currency.AmountValidator;

public record TradeTerms(long currencyCost, List<ItemAmount> items) {
    public TradeTerms {
        AmountValidator.requireNonNegative(currencyCost);
        items = List.copyOf(items);
    }

    public static void requireItemKey(String key) {
        if (key == null || !key.matches("[a-z][a-z0-9_]*|[a-z0-9_.-]+:[a-z0-9_./-]+")) {
            throw new IllegalArgumentException("Item key must be namespaced or an original item identifier");
        }
    }

    public record ItemAmount(String key, int amount) {
        public ItemAmount {
            requireItemKey(key);
            if (amount <= 0) throw new IllegalArgumentException("Item amount must be positive");
        }
    }
}
