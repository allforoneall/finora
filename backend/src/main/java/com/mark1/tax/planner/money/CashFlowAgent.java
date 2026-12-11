package com.mark1.tax.planner.money;

import com.mark1.tax.engine.Money;
import com.mark1.tax.planner.money.MoneyPlan.Line;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/** Where the monthly salary goes today. */
final class CashFlowAgent {

    private CashFlowAgent() {
    }

    static List<Line> today(Situation s) {
        List<Line> lines = new ArrayList<>();
        lines.add(new Line("Salary in hand", Money.format(s.salary()), "a month", null));
        lines.add(new Line("Expenses", Money.format(s.expenses()), null, share(s.expenses(), s)));
        if (s.sip().signum() > 0) {
            lines.add(new Line("Existing SIPs", Money.format(s.sip()), null, share(s.sip(), s)));
        }
        if (s.emi().signum() > 0) {
            lines.add(new Line("Loan EMIs", Money.format(s.emi()), null, share(s.emi(), s)));
        }
        BigDecimal surplus = s.surplus();
        if (surplus.signum() >= 0) {
            lines.add(new Line("Not invested", Money.format(surplus), surplus.signum() > 0 ? "the opportunity" : null, share(surplus, s)));
        } else {
            lines.add(new Line("Short each month", Money.format(surplus.negate()), "spending more than you earn", null));
        }
        return lines;
    }

    static Double share(BigDecimal part, Situation s) {
        if (s.salary().signum() <= 0) {
            return null;
        }
        return part.divide(s.salary(), 4, RoundingMode.HALF_UP).min(BigDecimal.ONE).doubleValue();
    }
}
