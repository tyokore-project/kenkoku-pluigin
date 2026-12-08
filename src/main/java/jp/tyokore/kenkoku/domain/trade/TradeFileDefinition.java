package jp.tyokore.kenkoku.domain.trade;

import java.util.List;
import java.util.Objects;
import jp.tyokore.kenkoku.domain.currency.AmountValidator;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;

public record TradeFileDefinition(String title, Type type, TradeTerms costs, long currencyReward,
                                  List<ItemAmount> itemRewards, Integer limit) {
    public enum Type { QUEST, SELL, BUY }

    public TradeFileDefinition {
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Trade title is required");
        Objects.requireNonNull(type);
        Objects.requireNonNull(costs);
        AmountValidator.requireNonNegative(currencyReward);
        itemRewards = List.copyOf(itemRewards);
        if (type == Type.QUEST && limit == null) limit = 1;
        if (limit != null && (type != Type.QUEST || limit <= 0)) {
            throw new IllegalArgumentException("Only quests may have a positive completion limit");
        }
    }
}
