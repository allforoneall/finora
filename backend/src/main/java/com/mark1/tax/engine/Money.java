package com.mark1.tax.engine;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class Money {

    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(0, RoundingMode.UNNECESSARY);

    private static final BigDecimal TEN = BigDecimal.TEN;
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private Money() {
    }

    public static BigDecimal nz(BigDecimal value) {
        return value == null ? ZERO : value.setScale(0, RoundingMode.HALF_UP);
    }

    public static BigDecimal rupees(long value) {
        return BigDecimal.valueOf(value).setScale(0, RoundingMode.UNNECESSARY);
    }

    public static BigDecimal roundRupee(BigDecimal value) {
        return nz(value).setScale(0, RoundingMode.HALF_UP);
    }

    /** Section 288A / 288B: nearest ₹10, with ₹5 and above rounding up. */
    public static BigDecimal roundToNearestTen(BigDecimal value) {
        return nz(value).divide(TEN, 0, RoundingMode.HALF_UP).multiply(TEN).setScale(0, RoundingMode.UNNECESSARY);
    }

    public static BigDecimal percent(BigDecimal amount, int percent) {
        return nz(amount).multiply(BigDecimal.valueOf(percent)).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    public static BigDecimal min(BigDecimal left, BigDecimal right) {
        return nz(left).min(nz(right));
    }

    public static BigDecimal max(BigDecimal left, BigDecimal right) {
        return nz(left).max(nz(right));
    }

    /** Indian grouping, "₹3,60,000". The JDK's en-IN format groups in thousands on some runtimes. */
    public static String format(BigDecimal value) {
        BigDecimal rounded = roundRupee(value);
        String digits = rounded.abs().toPlainString();
        StringBuilder grouped = new StringBuilder();
        int head = digits.length() - 3;
        if (head > 0) {
            String lakhs = digits.substring(0, head);
            for (int i = 0; i < lakhs.length(); i++) {
                if (i > 0 && (lakhs.length() - i) % 2 == 0) {
                    grouped.append(',');
                }
                grouped.append(lakhs.charAt(i));
            }
            grouped.append(',').append(digits.substring(head));
        } else {
            grouped.append(digits);
        }
        return (rounded.signum() < 0 ? "-₹" : "₹") + grouped;
    }
}
