package com.mark1.tax.planner.money;

import com.mark1.tax.engine.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/** What to do with money already saved: fill the emergency fund, then move the rest into funds gradually. */
final class SavingsAgent {

    static final int STP_MONTHS_MIN = 6;
    static final int STP_MONTHS_MAX = 9;
    /** Below this, an STP isn't worth setting up; spread it over the SIP funds instead. */
    private static final BigDecimal STP_FROM = new BigDecimal("300000");

    /**
     * @param emergencyPart  savings set aside for the emergency fund
     * @param emergencyGap   emergency fund still missing after that, to fill from the monthly surplus
     * @param toInvest       savings left to invest
     */
    record Split(BigDecimal emergencyPart, BigDecimal emergencyGap, BigDecimal toInvest, List<String> steps) {
    }

    private SavingsAgent() {
    }

    static Split split(Situation s, BigDecimal target) {
        BigDecimal needed = target.subtract(s.emergencyHeld()).max(BigDecimal.ZERO);
        BigDecimal emergencyPart = s.savings().min(needed);
        BigDecimal gap = needed.subtract(emergencyPart);
        BigDecimal toInvest = s.savings().subtract(emergencyPart);
        List<String> steps = new ArrayList<>();
        if (s.savings().signum() == 0) {
            return new Split(BigDecimal.ZERO, gap, BigDecimal.ZERO, steps);
        }
        if (emergencyPart.signum() > 0) {
            steps.add(Money.format(emergencyPart) + (s.emergencyHeld().signum() > 0 ? " tops up" : " goes to")
                    + " the emergency fund first.");
        }
        if (gap.signum() > 0) {
            steps.add("That still leaves the emergency fund " + Money.format(gap) + " short, so fill it from your monthly "
                    + "surplus before adding SIPs.");
        }
        steps.add("Money you'll need within 3 years (a car, wedding or house down payment) shouldn't go into equity. "
                + "Keep it in FDs or arbitrage funds.");
        if (toInvest.compareTo(STP_FROM) >= 0) {
            BigDecimal low = Rupees.nearest(toInvest.divide(BigDecimal.valueOf(STP_MONTHS_MAX), 0, RoundingMode.HALF_UP), 5_000);
            BigDecimal high = Rupees.nearest(toInvest.divide(BigDecimal.valueOf(STP_MONTHS_MIN), 0, RoundingMode.HALF_UP), 5_000);
            steps.add("Put the other " + Money.format(toInvest) + " in a liquid fund, then move " + Rupees.range(low, high)
                    + " a month into your equity funds through an STP (systematic transfer plan) over " + STP_MONTHS_MIN
                    + " to " + STP_MONTHS_MAX + " months. You avoid putting everything in at a market peak.");
        } else if (toInvest.signum() > 0) {
            steps.add("Spread the other " + Money.format(toInvest) + " across your SIP funds over the next 2 to 3 months.");
        }
        return new Split(emergencyPart, gap, toInvest, steps);
    }
}
