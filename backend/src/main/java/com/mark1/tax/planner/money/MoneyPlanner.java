package com.mark1.tax.planner.money;

import com.mark1.tax.engine.Money;
import com.mark1.tax.planner.PlannerContext;
import com.mark1.tax.planner.PlannerRules;
import com.mark1.tax.planner.portfolio.HoldingKind;
import com.mark1.tax.planner.portfolio.Portfolio.Finances;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds a whole-picture plan for salary, savings and SIPs by running one agent per section, each with fixed rules:
 * cash flow, protection, savings, monthly split, allocation, tax, projection and cautions.
 */
@Component
public class MoneyPlanner {

    private final PlannerRules rules;

    public MoneyPlanner(PlannerRules rules) {
        this.rules = rules;
    }

    /** The question to ask back when the plan can't be built yet, or null when it can. */
    public String missing(MoneyProfile profile, PlannerContext ctx) {
        Finances saved = ctx.portfolio().finances();
        if (profile.salary() == null && saved.monthlyIncome() == null) {
            return "What's your monthly salary in hand, and how much do you spend a month? For example, \"Salary 1.5 lakh "
                    + "in hand, I spend 40k, SIPs of 20k and 8 lakh in savings\".";
        }
        if (profile.expenses() == null && saved.monthlyExpenses() == null) {
            return "How much do you spend in a month? I need it to size your emergency fund and work out what's left to "
                    + "invest. For example, \"I spend 40k a month\".";
        }
        return null;
    }

    public MoneyPlan plan(PlannerContext ctx, MoneyProfile profile) {
        Situation s = situation(ctx, profile);
        BigDecimal target = ProtectionAgent.emergencyTarget(s);
        SavingsAgent.Split savings = SavingsAgent.split(s, target);
        SurplusAgent.Split monthly = SurplusAgent.split(s, savings);
        AllocationAgent.Allocation allocation = AllocationAgent.allocate(s);
        ProjectionAgent.Projection projection = ProjectionAgent.project(rules, monthly.newSip(), savings.toInvest());

        return new MoneyPlan(
                headline(s, savings, monthly),
                caveat(s, ctx),
                understood(s, ctx.portfolio().finances()),
                CashFlowAgent.today(s),
                ProtectionAgent.points(s, target),
                savings.steps(),
                monthly.lines(),
                monthly.stepUp(),
                allocation.forWhom(),
                allocation.slices(),
                allocation.notes(),
                TaxAgent.tips(ctx, rules),
                projection.lines(),
                projection.note(),
                CautionAgent.avoid(s),
                askNext(s, ctx));
    }

    private static Situation situation(PlannerContext ctx, MoneyProfile p) {
        Finances f = ctx.portfolio().finances();
        int equityFunds = (int) ctx.portfolio().holdings().stream().filter(h -> h.kind() == HoldingKind.EQUITY_FUND).count();
        return new Situation(p,
                first(p.salary(), f.monthlyIncome()),
                first(p.expenses(), f.monthlyExpenses()),
                first(p.sip(), null),
                first(p.emi(), f.existingEmis()),
                first(p.savings(), null),
                first(f.emergencyFund(), null),
                p.age(), p.risk(), f.risk(), equityFunds);
    }

    private static BigDecimal first(BigDecimal value, BigDecimal fallback) {
        return value != null ? value : fallback != null ? fallback : BigDecimal.ZERO;
    }

    static String headline(Situation s, SavingsAgent.Split savings, SurplusAgent.Split monthly) {
        List<String> parts = new ArrayList<>();
        if (savings.toInvest().signum() > 0 && savings.emergencyPart().signum() > 0) {
            parts.add("Keep " + Money.format(savings.emergencyPart()) + " of your " + Money.format(s.savings())
                    + " as an emergency fund and move the other " + Money.format(savings.toInvest())
                    + " into mutual funds gradually over " + SavingsAgent.STP_MONTHS_MIN + " to " + SavingsAgent.STP_MONTHS_MAX + " months.");
        } else if (savings.toInvest().signum() > 0) {
            parts.add("Your emergency fund is already covered, so move your " + Money.format(savings.toInvest())
                    + " into mutual funds gradually over " + SavingsAgent.STP_MONTHS_MIN + " to " + SavingsAgent.STP_MONTHS_MAX + " months.");
        } else if (s.savings().signum() > 0) {
            parts.add("Your " + Money.format(s.savings()) + " should all go into an emergency fund first.");
        }
        BigDecimal surplus = s.surplus();
        if (monthly.extraSip().signum() > 0) {
            parts.add(s.sip().signum() > 0
                    ? "Raise your monthly investing from " + Money.format(s.sip()) + " to about " + Money.format(monthly.newSip()) + "."
                    : "Start SIPs of about " + Money.format(monthly.extraSip()) + " a month.");
        }
        if (surplus.signum() > 0) {
            parts.add("Right now " + Money.format(surplus) + " of your salary isn't invested each month. Putting that to work "
                    + "matters more than which fund you pick.");
        } else {
            parts.add("Your spending, SIPs and EMIs already use all of your " + Money.format(s.salary())
                    + " salary, so the first step is freeing up cash each month.");
        }
        return "The core plan: " + String.join(" ", parts);
    }

    private static String caveat(Situation s, PlannerContext ctx) {
        List<String> unknown = new ArrayList<>();
        if (s.age() == null) {
            unknown.add("your age");
        }
        unknown.add("your goals and when you need the money");
        if (s.profile().emi() == null && ctx.portfolio().finances().existingEmis() == null) {
            unknown.add("any loans");
        }
        if (ctx.slabRateAssumed()) {
            unknown.add("your tax regime");
        }
        return "A general framework, not personalised advice. It doesn't yet know " + joined(unknown)
                + ". For large decisions, consider a SEBI-registered investment adviser.";
    }

    private static List<String> understood(Situation s, Finances saved) {
        List<String> out = new ArrayList<>();
        MoneyProfile p = s.profile();
        out.add(p.salary() == null ? "Salary " + Money.format(s.salary()) + " a month, from your profile"
                : p.salaryWasYearly() ? "Salary read as " + Money.format(s.salary()) + " a month (your yearly figure ÷ 12, before tax)"
                : "Salary " + Money.format(s.salary()) + " a month in hand");
        out.add("Spending " + Money.format(s.expenses()) + " a month" + (p.expenses() == null ? ", from your profile" : ""));
        out.add(p.sip() == null ? "No existing SIPs mentioned" : "Existing SIPs " + Money.format(s.sip()) + " a month");
        if (s.emi().signum() > 0) {
            out.add("EMIs " + Money.format(s.emi()) + " a month" + (p.emi() == null ? ", from your profile" : ""));
        }
        out.add(p.savings() == null ? "No savings balance mentioned" : "Savings " + Money.format(s.savings()));
        if (saved.emergencyFund() != null && saved.emergencyFund().signum() > 0) {
            out.add("Emergency fund " + Money.format(saved.emergencyFund()) + " already set aside, from your profile");
        }
        if (s.age() != null) {
            out.add("Age " + s.age());
        }
        return out;
    }

    private static List<String> askNext(Situation s, PlannerContext ctx) {
        List<String> ask = new ArrayList<>();
        if (s.age() == null) {
            ask.add("Your age");
        }
        ask.add("Your goals and when you need the money: a house, a child's education, retirement");
        if (ctx.portfolio().holdings().isEmpty()) {
            ask.add("The funds you hold now, so overlap can be checked. Add them under Portfolio");
        }
        if (s.profile().emi() == null && ctx.portfolio().finances().existingEmis() == null) {
            ask.add("Any loans or EMIs");
        }
        if (ctx.slabRateAssumed()) {
            ask.add("Whether you're on the old or new tax regime");
        }
        return ask;
    }

    private static String joined(List<String> items) {
        if (items.size() == 1) {
            return items.get(0);
        }
        return String.join(", ", items.subList(0, items.size() - 1)) + " or " + items.get(items.size() - 1);
    }
}
