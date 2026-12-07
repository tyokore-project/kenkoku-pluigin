package jp.tyokore.kenkoku.application.trade;

import java.util.List;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TradeValidatorTest {
    @Test void acceptsMultipleStacksAndDataBalanceWithoutWallet() {
        var terms = new TradeTerms(20, List.of(new ItemAmount("minecraft:iron_ingot", 10)));
        var stock = List.of(new ItemAmount("minecraft:iron_ingot", 4), new ItemAmount("minecraft:iron_ingot", 6));
        assertEquals(TradeValidator.Result.READY, TradeValidator.validate(terms, 20, stock));
        assertEquals(2, stock.size());
        assertEquals(4, stock.getFirst().amount());
        assertEquals(TradeValidator.Result.INSUFFICIENT_BALANCE, TradeValidator.validate(terms, 19, stock));
        assertEquals(TradeValidator.Result.INSUFFICIENT_ITEMS, TradeValidator.validate(terms, 20, stock.subList(0, 1)));
    }

    @Test void aggregatesDuplicateCostsWithoutCountingAStackTwice() {
        var terms = new TradeTerms(0, List.of(new ItemAmount("minecraft:diamond", 2), new ItemAmount("minecraft:diamond", 3)));
        assertEquals(TradeValidator.Result.INSUFFICIENT_ITEMS, TradeValidator.validate(terms, 0, List.of(new ItemAmount("minecraft:diamond", 4))));
        assertEquals(TradeValidator.Result.READY, TradeValidator.validate(terms, 0, List.of(new ItemAmount("minecraft:diamond", 5))));
    }

    @Test void distinguishesOriginalIdentifiersFromVanillaMaterials() {
        var terms = new TradeTerms(0, List.of(new ItemAmount("miner_potato", 1)));
        assertEquals(TradeValidator.Result.INSUFFICIENT_ITEMS, TradeValidator.validate(terms, 0, List.of(new ItemAmount("minecraft:potato", 64))));
        assertEquals(TradeValidator.Result.READY, TradeValidator.validate(terms, 0, List.of(new ItemAmount("miner_potato", 1))));
        assertEquals(TradeValidator.Result.READY, TradeValidator.validate(new TradeTerms(0, List.of()), 0, List.of()));
    }

    @Test void aggregatesBeyondIntegerRangeAndRejectsMalformedTerms() {
        var items = List.of(new ItemAmount("minecraft:stone", Integer.MAX_VALUE), new ItemAmount("minecraft:stone", Integer.MAX_VALUE));
        assertEquals(TradeValidator.Result.READY, TradeValidator.validate(new TradeTerms(Long.MAX_VALUE, items), Long.MAX_VALUE, items));
        assertThrows(IllegalArgumentException.class, () -> new TradeTerms(-1, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ItemAmount("minecraft:stone", 0));
        assertThrows(IllegalArgumentException.class, () -> new ItemAmount("bad key", 1));
    }
}
