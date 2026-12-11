package com.mark1.tax.planner.money;

import com.mark1.tax.engine.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class Rupees {

    private static final BigDecimal LAKH = new BigDecimal("100000");
    private static final BigDecimal CRORE = new BigDecimal("10000000");

    private Rupees() {
    }

    static BigDecimal down(BigDecimal value, long step) {
        BigDecimal s = BigDecimal.valueOf(step);
        return value.divide(s, 0, RoundingMode.FLOOR).multiply(s);
    }

    static BigDecimal up(BigDecimal value, long step) {
        BigDecimal s = BigDecimal.valueOf(step);
        return value.divide(s, 0, RoundingMode.CEILING).multiply(s);
    }

    static BigDecimal nearest(BigDecimal value, long step) {
        BigDecimal s = BigDecimal.valueOf(step);
        return value.divide(s, 0, RoundingMode.HALF_UP).multiply(s);
    }

    /** "₹2.24 crore", "₹27.9 lakh" or "₹45,000", for large rounded figures such as projections. */
    static String compact(BigDecimal value) {
        if (value.compareTo(CRORE) >= 0) {
            return "₹" + value.divide(CRORE, 2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + " crore";
        }
        if (value.compareTo(LAKH) >= 0) {
            return "₹" + value.divide(LAKH, 1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + " lakh";
        }
        return Money.format(value);
    }

    static String range(BigDecimal low, BigDecimal high) {
        return low.compareTo(high) == 0 ? Money.format(low) : Money.format(low) + "–" + Money.format(high);
    }
}
