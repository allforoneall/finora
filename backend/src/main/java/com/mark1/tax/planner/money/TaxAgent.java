package com.mark1.tax.planner.money;

import com.mark1.tax.engine.Money;
import com.mark1.tax.planner.PlannerContext;
import com.mark1.tax.planner.PlannerRules;

import java.util.ArrayList;
import java.util.List;

/** Deductions and yearly gain harvesting that raise returns after tax. */
final class TaxAgent {

    private TaxAgent() {
    }

    static List<String> tips(PlannerContext ctx, PlannerRules rules) {
        List<String> tips = new ArrayList<>();
        tips.add("Ask your employer about NPS under section 80CCD(2). Up to 14% of basic salary is deductible even in the "
                + "new regime.");
        tips.add("On the old regime, use ₹1,50,000 under 80C (ELSS, PPF, EPF), health insurance under 80D, and another "
                + "₹50,000 in NPS under 80CCD(1B).");
        String harvest = "Every year, sell and buy back enough equity fund units to book up to "
                + Money.format(rules.capitalGains().equityLongTermExemption()) + " of long-term gains tax-free.";
        if (ctx.exemptionLeft() != null && ctx.exemptionLeft().signum() > 0) {
            harvest += " " + Money.format(ctx.exemptionLeft()) + " of this year's limit is still unused.";
        }
        tips.add(harvest);
        if (!ctx.slabRateAssumed() && ctx.slabRatePercent() != null && ctx.slabRatePercent().signum() > 0) {
            tips.add("Your next rupee of income is taxed at " + ctx.slabRatePercent().stripTrailingZeros().toPlainString()
                    + "%, so every deduction you use saves that much of what you put in.");
        }
        return tips;
    }
}
