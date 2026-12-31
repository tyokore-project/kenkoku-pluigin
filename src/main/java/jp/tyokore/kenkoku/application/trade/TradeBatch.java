package jp.tyokore.kenkoku.application.trade;

import java.util.function.Supplier;
import jp.tyokore.kenkoku.application.trade.TradeService.Result;

public record TradeBatch(int completed, Result last) {
    public static TradeBatch run(int count, Supplier<Result> execute) {
        if (count < 1 || count > 64) throw new IllegalArgumentException("Invalid trade count");
        for (int i = 0; i < count; i++) {
            Result result = execute.get();
            if (result != Result.SUCCESS) return new TradeBatch(i, result);
        }
        return new TradeBatch(count, Result.SUCCESS);
    }
}
