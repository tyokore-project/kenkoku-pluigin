package jp.tyokore.kenkoku.domain.currency;

public final class AmountValidator {
    private AmountValidator() {}

    public static long parse(String input) {
        if (input == null || !input.matches("[0-9]+")) {
            throw new IllegalArgumentException("Amount must be a non-negative integer");
        }
        try {
            return Long.parseLong(input);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Amount exceeds the supported range", e);
        }
    }

    public static long requireNonNegative(long amount) {
        if (amount < 0) throw new IllegalArgumentException("Amount must not be negative");
        return amount;
    }
}
