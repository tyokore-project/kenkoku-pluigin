package jp.tyokore.kenkoku.application.trade;

import static org.junit.jupiter.api.Assertions.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import jp.tyokore.kenkoku.application.trade.TradeService.Result;

class TradeBatchTest {
    @Test void stopsAtEveryFailureIncludingUncertainSettlement() {
        for (var failure : Result.values()) {
            if (failure == Result.SUCCESS) continue;
            var calls = new AtomicInteger();
            var batch = TradeBatch.run(64, () -> calls.incrementAndGet() == 2 ? failure : Result.SUCCESS);
            assertEquals(new TradeBatch(1, failure), batch);
            assertEquals(2, calls.get());
        }
    }

    @Test void enforcesBoundsAndRunsExactlyTheSelectedNumber() {
        for (int n : new int[]{1, 8, 16, 32, 64}) {
            var calls = new AtomicInteger();
            assertEquals(n, TradeBatch.run(n, () -> {
                calls.incrementAndGet();
                return Result.SUCCESS;
            }).completed());
            assertEquals(n, calls.get());
        }
        for (int n : new int[]{0, 65}) assertThrows(IllegalArgumentException.class,
                () -> TradeBatch.run(n, () -> Result.SUCCESS));
    }
}
