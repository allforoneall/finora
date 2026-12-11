package com.mark1.tax.planner.money;

import com.mark1.tax.engine.Money;
import com.mark1.tax.planner.money.MoneyPlan.Point;

import java.math.BigDecimal;
import java.util.List;

/** Emergency fund and insurance, which come before investing more. */
final class ProtectionAgent {

    static final int EMERGENCY_MONTHS_MIN = 6;
    static final int EMERGENCY_MONTHS_MAX = 9;
    private static final int COVER_TIMES_MIN = 10;
    private static final int COVER_TIMES_MAX = 15;

    private ProtectionAgent() {
    }

    /** Nine months of spending and EMIs, rounded up to a figure that's easy to remember. */
    static BigDecimal emergencyTarget(Situation s) {
        BigDecimal high = s.expenses().add(s.emi()).multiply(BigDecimal.valueOf(EMERGENCY_MONTHS_MAX));
        return Rupees.up(high, high.compareTo(new BigDecimal("100000")) >= 0 ? 50_000 : 10_000);
    }

    static List<Point> points(Situation s, BigDecimal target) {
        String why = " in a liquid fund or sweep-in FD, so a job loss or hospital bill never forces you to sell investments "
                + "in a falling market.";
        String fund;
        if (s.emergencyHeld().compareTo(target) >= 0) {
            fund = "You already have " + Money.format(s.emergencyHeld()) + " set aside, which covers " + EMERGENCY_MONTHS_MIN
                    + " to " + EMERGENCY_MONTHS_MAX + " months of spending. Keep it in a liquid fund or sweep-in FD.";
        } else if (s.emergencyHeld().signum() > 0) {
            fund = "Aim for " + Money.format(target) + " (" + EMERGENCY_MONTHS_MIN + " to " + EMERGENCY_MONTHS_MAX
                    + " months of spending and EMIs). You have " + Money.format(s.emergencyHeld()) + ", so add "
                    + Money.format(target.subtract(s.emergencyHeld())) + " and keep it all" + why;
        } else {
            fund = "Keep " + Money.format(target) + " (" + EMERGENCY_MONTHS_MIN + " to " + EMERGENCY_MONTHS_MAX
                    + " months of spending and EMIs)" + why;
        }
        BigDecimal yearly = s.salary().multiply(BigDecimal.valueOf(12));
        String cover = "Pure term cover of " + COVER_TIMES_MIN + " to " + COVER_TIMES_MAX + " times your yearly income, about "
                + Rupees.compact(Rupees.nearest(yearly.multiply(BigDecimal.valueOf(COVER_TIMES_MIN)), 500_000)) + " to "
                + Rupees.compact(Rupees.nearest(yearly.multiply(BigDecimal.valueOf(COVER_TIMES_MAX)), 500_000))
                + ", if anyone depends on your income. Term plans are cheapest when you're young.";
        String health = "Your own health policy of ₹10 lakh plus a super top-up, even if your employer covers you. "
                + "Employer cover ends when the job does.";
        return List.of(new Point("Emergency fund", fund), new Point("Term life insurance", cover),
                new Point("Health insurance", health));
    }
}
