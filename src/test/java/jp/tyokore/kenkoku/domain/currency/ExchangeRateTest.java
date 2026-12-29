package jp.tyokore.kenkoku.domain.currency;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ExchangeRateTest {
    private static String japaneseMessage(IllegalArgumentException e) {
        assertTrue(e.getMessage() != null && e.getMessage().matches(".*[ぁ-んァ-ヶ一-龯].*"),
                "例外メッセージは日本語である必要があります: " + e.getMessage());
        return e.getMessage();
    }

    @Test void rejectsNonPositiveRatio() {
        for (long[] pair : new long[][]{{0, 1}, {-1, 1}, {1, 0}, {1, -1}, {0, 0}}) {
            japaneseMessage(assertThrows(IllegalArgumentException.class,
                    () -> new ExchangeRate(pair[0], pair[1])));
        }
    }

    @Test void sameCurrencyIsOneToOne() {
        ExchangeRate rate = new ExchangeRate(1, 1);
        assertEquals(123, rate.toGold(123));
        assertEquals(123, rate.fromGold(123));
        ExchangeRate scaled = new ExchangeRate(7, 7);
        assertEquals(123, scaled.toGold(123));
        assertEquals(123, scaled.fromGold(123));
    }

    @Test void convertsExactRatioAndTruncatesEachStage() {
        ExchangeRate a = new ExchangeRate(10, 100);
        ExchangeRate b = new ExchangeRate(10, 40);
        assertEquals(10, a.toGold(100));
        assertEquals(40, b.fromGold(10));

        ExchangeRate third = new ExchangeRate(1, 3);
        assertEquals(3, third.toGold(10));
        ExchangeRate inverse = new ExchangeRate(3, 10);
        assertEquals(13, inverse.fromGold(4));
    }

    @Test void rejectsNonPositiveAmount() {
        ExchangeRate rate = new ExchangeRate(10, 100);
        for (long amount : new long[]{0, -1}) {
            japaneseMessage(assertThrows(IllegalArgumentException.class, () -> rate.toGold(amount)));
            japaneseMessage(assertThrows(IllegalArgumentException.class, () -> rate.fromGold(amount)));
        }
    }

    @Test void rejectsZeroResult() {
        ExchangeRate rate = new ExchangeRate(10, 100);
        japaneseMessage(assertThrows(IllegalArgumentException.class, () -> rate.toGold(1)));
        ExchangeRate inverse = new ExchangeRate(100, 10);
        japaneseMessage(assertThrows(IllegalArgumentException.class, () -> inverse.fromGold(1)));
    }

    @Test void computesExactIntermediateProductWithBigInteger() {
        ExchangeRate equal = new ExchangeRate(Long.MAX_VALUE, Long.MAX_VALUE);
        assertEquals(Long.MAX_VALUE, equal.toGold(Long.MAX_VALUE));
        assertEquals(Long.MAX_VALUE, equal.fromGold(Long.MAX_VALUE));
    }

    @Test void rejectsResultAboveLongMaximum() {
        ExchangeRate rate = new ExchangeRate(Long.MAX_VALUE, 1);
        japaneseMessage(assertThrows(IllegalArgumentException.class, () -> rate.toGold(Long.MAX_VALUE)));
        ExchangeRate inverse = new ExchangeRate(1, Long.MAX_VALUE);
        japaneseMessage(assertThrows(IllegalArgumentException.class, () -> inverse.fromGold(Long.MAX_VALUE)));
    }
}
