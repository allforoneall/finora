package com.mark1.tax.planner.money;

import com.mark1.tax.engine.Money;
import com.mark1.tax.planner.PlannerRules;
import com.mark1.tax.planner.PlannerRules.Scenario;
import com.mark1.tax.planner.loan.LoanMath;
import com.mark1.tax.planner.money.MoneyPlan.Line;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** What the plan could grow to, at the planning rules' moderate equity return. Illustrative, not a forecast. */
final class ProjectionAgent {

    static final int YEARS = 10;
    private static final String ASSET = "EQUITY_FLEXI";

    record Projection(BigDecimal ratePercent, List<Line> lines, String note) {
    }

    private ProjectionAgent() {
    }

    static Projection project(PlannerRules rules, BigDecimal monthlySip, BigDecimal lumpSum) {
        BigDecimal rate = rules.asset(ASSET).returnFor(Scenario.MODERATE);
        BigDecimal monthly = LoanMath.monthlyFromYearly(rate);
        int months = YEARS * 12;
        List<Line> lines = new ArrayList<>();
        if (monthlySip.signum() > 0) {
            lines.add(new Line(Money.format(monthlySip) + " a month, flat",
                    "about " + Rupees.compact(LoanMath.growMonthly(monthlySip, monthly, months)), null, null));
            lines.add(new Line("Same SIP raised " + SurplusAgent.STEP_UP_PERCENT + "% a year",
                    "about " + Rupees.compact(steppedUp(monthlySip, monthly)), null, null));
        }
        if (lumpSum.signum() > 0) {
            lines.add(new Line("The " + Money.format(lumpSum) + " from savings",
                    "about " + Rupees.compact(LoanMath.grow(lumpSum, monthly, months)), null, null));
        }
        String r = rate.stripTrailingZeros().toPlainString();
        String note = "Rough figures after " + YEARS + " years at " + r + "% a year, before tax. Real returns come in "
                + "uneven years, including some with losses. " + r + "% is Finora's planning assumption for diversified "
                + "equity funds, not a forecast.";
        return new Projection(rate, lines, note);
    }

    /** Monthly deposits raised by the step-up percent at the start of each year. */
    static BigDecimal steppedUp(BigDecimal sip, BigDecimal monthlyRate) {
        BigDecimal value = BigDecimal.ZERO;
        BigDecimal deposit = sip;
        BigDecimal step = BigDecimal.ONE.add(BigDecimal.valueOf(SurplusAgent.STEP_UP_PERCENT).movePointLeft(2));
        for (int year = 0; year < YEARS; year++) {
            value = LoanMath.grow(value, monthlyRate, 12).add(LoanMath.growMonthly(deposit, monthlyRate, 12));
            deposit = deposit.multiply(step);
        }
        return value;
    }
}
