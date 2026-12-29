package jp.tyokore.kenkoku.domain.currency;

import java.math.BigInteger;

public record ExchangeRate(long gold, long units) {
    public ExchangeRate {
        if (gold <= 0 || units <= 0) {
            throw new IllegalArgumentException("レートの金と通貨量は正の整数で指定してください。");
        }
    }

    public long toGold(long amount) {
        return convert(amount, gold, units);
    }

    public long fromGold(long amount) {
        return convert(amount, units, gold);
    }

    private static long convert(long amount, long numerator, long denominator) {
        if (amount <= 0) {
            throw new IllegalArgumentException("金額は正の整数で指定してください。");
        }
        BigInteger quotient = BigInteger.valueOf(amount)
                .multiply(BigInteger.valueOf(numerator))
                .divide(BigInteger.valueOf(denominator));
        if (quotient.signum() == 0) {
            throw new IllegalArgumentException("換算結果が0になるため計算できません。");
        }
        if (quotient.compareTo(BigInteger.valueOf(Long.MAX_VALUE)) > 0) {
            throw new IllegalArgumentException("換算結果が扱える上限を超えています。");
        }
        return quotient.longValue();
    }
}
