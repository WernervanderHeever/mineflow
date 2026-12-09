package com.mineflow.common.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Financial arithmetic helpers. All amounts are BigDecimal with scale 4 (NUMERIC(19,4));
 * floating-point types are never used for money.
 */
public final class Money {

    public static final int SCALE = 4;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private Money() {
    }

    public static BigDecimal scale(BigDecimal value) {
        return value == null ? null : value.setScale(SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal lineTotal(BigDecimal quantity, BigDecimal unitPrice) {
        return scale(quantity.multiply(unitPrice));
    }

    public static BigDecimal percentageOf(BigDecimal amount, BigDecimal ratePercent) {
        return scale(amount.multiply(ratePercent).divide(HUNDRED, SCALE + 4, RoundingMode.HALF_UP));
    }

    public static boolean isNegative(BigDecimal value) {
        return value != null && value.signum() < 0;
    }
}
