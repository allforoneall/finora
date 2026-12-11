package com.mark1.tax.planner.money;

import com.mark1.tax.engine.Money;
import com.mark1.tax.planner.money.MoneyPlan.Line;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** How the salary should be split from now on: more SIPs, with a cash buffer for irregular costs. */
final class SurplusAgent {

    /** Share of the uninvested surplus that goes into new SIPs; the rest is the buffer. */
    private static final BigDecimal TO_SIP = new BigDecimal("0.70");
    static final int STEP_UP_PERCENT = 10;

    record Split(BigDecimal extraSip, BigDecimal buffer, BigDecimal newSip, List<Line> lines, String stepUp) {
    }

    private SurplusAgent() {
    }

    static Split split(Situation s, SavingsAgent.Split savings) {
        BigDecimal surplus = s.surplus().max(BigDecimal.ZERO);
        BigDecimal extra = Rupees.down(surplus.multiply(TO_SIP), 5_000);
        BigDecimal buffer = surplus.subtract(extra);
        BigDecimal newSip = s.sip().add(extra);
        List<Line> lines = new ArrayList<>();
        if (s.sip().signum() > 0) {
            lines.add(new Line("Existing SIPs", Money.format(s.sip()), "keep these running", CashFlowAgent.share(s.sip(), s)));
        }
        if (extra.signum() > 0) {
            lines.add(new Line(s.sip().signum() > 0 ? "Additional SIPs" : "New SIPs", Money.format(extra),
                    "split as in the target mix below", CashFlowAgent.share(extra, s)));
        }
        if (buffer.signum() > 0) {
            lines.add(new Line("Buffer", Money.format(buffer), savings.emergencyGap().signum() > 0
                    ? "to the emergency fund until it's full" : "travel, gadgets, yearly premiums, short goals",
                    CashFlowAgent.share(buffer, s)));
        }
        lines.add(new Line("Expenses", Money.format(s.expenses()), null, CashFlowAgent.share(s.expenses(), s)));
        if (s.emi().signum() > 0) {
            lines.add(new Line("Loan EMIs", Money.format(s.emi()), null, CashFlowAgent.share(s.emi(), s)));
        }
        String stepUp = surplus.signum() > 0
                ? "Raise your SIPs by " + STEP_UP_PERCENT + "% every year, ideally when your salary goes up. The step-up "
                        + "matters more than picking the \"best\" fund."
                : "Your spending, SIPs and EMIs already use the whole salary. Free up even a small amount each month "
                        + "before adding SIPs, and keep the ones you have.";
        return new Split(extra, buffer, newSip, lines, stepUp);
    }
}
