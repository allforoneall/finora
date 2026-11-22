package com.mark1.tax.planner.loan;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/** Reducing-balance EMI and present values. Rates are yearly percents; periods are months. */
public final class LoanMath {

    private static final MathContext MC = MathContext.DECIMAL64;
    private static final BigDecimal TWELVE_HUNDRED = new BigDecimal("1200");

    private LoanMath() {
    }

    public static BigDecimal emi(BigDecimal principal, BigDecimal yearlyRatePercent, int months) {
        if (months <= 0) {
            return principal;
        }
        BigDecimal r = yearlyRatePercent.divide(TWELVE_HUNDRED, MC);
        if (r.signum() == 0) {
            return principal.divide(BigDecimal.valueOf(months), 2, RoundingMode.HALF_UP);
        }
        BigDecimal growth = BigDecimal.ONE.add(r).pow(months, MC);
        return principal.multiply(r).multiply(growth).divide(growth.subtract(BigDecimal.ONE), 2, RoundingMode.HALF_UP);
    }

    /** Monthly rate equivalent to a yearly compound return. */
    public static BigDecimal monthlyFromYearly(BigDecimal yearlyPercent) {
        double monthly = Math.pow(1 + yearlyPercent.doubleValue() / 100, 1.0 / 12) - 1;
        return BigDecimal.valueOf(monthly);
    }

    /** Today's value of {@code months} equal monthly payments, discounted at {@code monthlyRate}. */
    public static BigDecimal presentValueOfPayments(BigDecimal payment, BigDecimal monthlyRate, int months) {
        if (monthlyRate.signum() == 0) {
            return payment.multiply(BigDecimal.valueOf(months));
        }
        BigDecimal discount = BigDecimal.ONE.divide(BigDecimal.ONE.add(monthlyRate).pow(months, MC), MC);
        return payment.multiply(BigDecimal.ONE.subtract(discount)).divide(monthlyRate, 2, RoundingMode.HALF_UP);
    }

    public static BigDecimal grow(BigDecimal amount, BigDecimal monthlyRate, int months) {
        return amount.multiply(BigDecimal.ONE.add(monthlyRate).pow(months, MC)).setScale(2, RoundingMode.HALF_UP);
    }

    /** Future value of equal monthly deposits made at the start of each month. */
    public static BigDecimal growMonthly(BigDecimal deposit, BigDecimal monthlyRate, int months) {
        if (monthlyRate.signum() == 0) {
            return deposit.multiply(BigDecimal.valueOf(months));
        }
        BigDecimal factor = BigDecimal.ONE.add(monthlyRate).pow(months, MC).subtract(BigDecimal.ONE)
                .divide(monthlyRate, MC).multiply(BigDecimal.ONE.add(monthlyRate));
        return deposit.multiply(factor).setScale(2, RoundingMode.HALF_UP);
    }
}
