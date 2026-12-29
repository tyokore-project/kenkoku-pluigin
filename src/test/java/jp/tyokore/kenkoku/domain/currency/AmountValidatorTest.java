package jp.tyokore.kenkoku.domain.currency;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AmountValidatorTest {
    @Test void acceptsZeroAndMaximum() {
        assertEquals(0, AmountValidator.parse("0"));
        assertEquals(Long.MAX_VALUE, AmountValidator.parse("9223372036854775807"));
        assertEquals(42, AmountValidator.requireNonNegative(42));
    }
    @Test void rejectsNegativeAndOutOfRange() {
        for (String input : new String[]{"-1", "9223372036854775808", "1.5", "", "abc", " 1", "+1", "-0"}) {
            assertThrows(IllegalArgumentException.class, () -> AmountValidator.parse(input), input);
        }
        assertThrows(IllegalArgumentException.class, () -> AmountValidator.requireNonNegative(-1));
        assertThrows(IllegalArgumentException.class, () -> AmountValidator.parse(null));
    }
}
