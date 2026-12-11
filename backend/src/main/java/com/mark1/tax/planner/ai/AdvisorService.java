package com.mark1.tax.planner.ai;

import com.mark1.tax.engine.Money;
import com.mark1.tax.planner.Disclosures;
import com.mark1.tax.planner.PlannerContext;
import com.mark1.tax.planner.PlannerContextFactory;
import com.mark1.tax.planner.ai.Narrator.Narration;
import com.mark1.tax.planner.ai.QuestionParser.Intent;
import com.mark1.tax.planner.ai.QuestionParser.Parsed;
import com.mark1.tax.planner.invest.InvestRequest;
import com.mark1.tax.planner.invest.InvestmentPlan;
import com.mark1.tax.planner.invest.InvestmentPlanner;
import com.mark1.tax.planner.loan.FundingPlanner;
import com.mark1.tax.planner.loan.FundingReport;
import com.mark1.tax.planner.loan.FundingRequest;
import com.mark1.tax.planner.money.MoneyPlan;
import com.mark1.tax.planner.money.MoneyPlanner;
import com.mark1.tax.planner.money.MoneyProfile;
import com.mark1.tax.planner.money.ProfileReader;
import com.mark1.tax.planner.withdraw.WithdrawalPlan;
import com.mark1.tax.planner.withdraw.WithdrawalPlanner;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

/** Answers a typed question by running the matching planner; wording only, never numbers, may come from a model. */
@Service
public class AdvisorService {

    private static final int DEFAULT_TENURE = 12;
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000000");

    private final PlannerContextFactory contexts;
    private final WithdrawalPlanner withdrawals;
    private final FundingPlanner funding;
    private final InvestmentPlanner investments;
    private final Explainers explainers;
    private final Narrator narrator;
    private final MoneyPlanner moneyPlanner;

    public AdvisorService(PlannerContextFactory contexts, WithdrawalPlanner withdrawals, FundingPlanner funding,
                          InvestmentPlanner investments, Explainers explainers, Narrator narrator, MoneyPlanner moneyPlanner) {
        this.contexts = contexts;
        this.moneyPlanner = moneyPlanner;
        this.withdrawals = withdrawals;
        this.funding = funding;
        this.investments = investments;
        this.explainers = explainers;
        this.narrator = narrator;
    }

    public AskAnswer ask(Long userId, String question) {
        MoneyProfile profile = ProfileReader.read(question);
        if (profile.asksForPlan()) {
            return moneyPlan(userId, question, profile);
        }
        Parsed parsed = QuestionParser.parse(question);
        BigDecimal amount = parsed.amount() != null && parsed.amount().compareTo(MAX_AMOUNT) <= 0 ? parsed.amount() : null;
        Integer months = parsed.months();
        Intent intent = parsed.intent();

        if (intent == Intent.EXPLAIN) {
            String text = explainers.explain(question).orElse(
                    "I can work out the cheapest way to raise money, which investments to sell for the least tax, or how to "
                            + "invest a sum for a goal. Try \"I need 3 lakh for 12 months\", \"Withdraw 1 lakh\" or "
                            + "\"Invest 5 lakh for 5 years\". I can also explain terms like LTCG, exit load or loans against funds.");
            return answer(question, intent, amount, months, text, List.of(), null, null, null, null);
        }
        if (amount == null) {
            String what = switch (intent) {
                case NEED_MONEY -> "How much do you need, and for how long? For example, \"I need 2 lakh for 18 months\".";
                case WITHDRAW -> "How much do you want to withdraw? For example, \"Withdraw 75,000\".";
                default -> "How much do you want to invest, and for how long? For example, \"Invest 5 lakh for 5 years\".";
            };
            return answer(question, intent, null, months, what, List.of(), "amount", null, null, null);
        }

        PlannerContext ctx = contexts.forUser(userId);
        switch (intent) {
            case WITHDRAW -> {
                if (ctx.portfolio().holdings().isEmpty()) {
                    return answer(question, intent, amount, months,
                            "Add your investments under Portfolio first, so I can see what you could sell and the tax on each.",
                            List.of(), "portfolio", null, null, null);
                }
                WithdrawalPlan plan = withdrawals.plan(ctx, amount);
                return narrated(question, intent, amount, months, plan.summary(), plan.reasons(), plan, null, null);
            }
            case NEED_MONEY -> {
                int tenure = months == null ? DEFAULT_TENURE : Math.max(3, Math.min(84, months));
                FundingReport report = funding.plan(ctx, new FundingRequest(amount, null, tenure, null, null, null, null));
                String note = months == null ? " I assumed you'd repay over " + DEFAULT_TENURE + " months; tell me if it's different." : "";
                return narrated(question, intent, amount, tenure, report.summary() + note, report.reasons(), null, report, null);
            }
            default -> {
                if (months == null) {
                    return answer(question, intent, amount, null,
                            "When will you need this money? The time you can stay invested decides how much can go into "
                                    + "equity. For example, \"Invest " + Money.format(amount) + " for 5 years\".",
                            List.of(), "months", null, null, null);
                }
                int horizon = Math.max(1, Math.min(480, months));
                InvestmentPlan plan = investments.plan(ctx, new InvestRequest(amount, horizon, null, null, null));
                return narrated(question, intent, amount, horizon, plan.summary(), plan.reasons(), null, null, plan);
            }
        }
    }

    /** Salary, spending, savings and SIPs in one question: each agent in {@link MoneyPlanner} answers one part. */
    private AskAnswer moneyPlan(Long userId, String question, MoneyProfile profile) {
        PlannerContext ctx = contexts.forUser(userId);
        String missing = moneyPlanner.missing(profile, ctx);
        if (missing != null) {
            return answer(question, Intent.PLAN, profile.savings(), null, missing, List.of(), "income", null, null, null);
        }
        MoneyPlan plan = moneyPlanner.plan(ctx, profile);
        Narration narration = narrator.narrate(question, plan.headline() + "\n- " + String.join("\n- ", plan.understood()));
        String text = narration.byModel() ? narration.text() : plan.headline();
        return new AskAnswer(question, Intent.PLAN, profile.savings(), null, text, List.of(), null, null, null, null, plan,
                narration.byModel(), Disclosures.GENERAL);
    }

    private AskAnswer narrated(String question, Intent intent, BigDecimal amount, Integer months, String summary,
                               List<String> reasons, WithdrawalPlan withdrawal, FundingReport report, InvestmentPlan investment) {
        String facts = summary + (reasons.isEmpty() ? "" : "\n- " + String.join("\n- ", reasons));
        Narration narration = narrator.narrate(question, facts);
        String text = narration.byModel() ? narration.text() : summary;
        return new AskAnswer(question, intent, amount, months, text, reasons, null, withdrawal, report, investment, null,
                narration.byModel(), Disclosures.GENERAL);
    }

    private static AskAnswer answer(String question, Intent intent, BigDecimal amount, Integer months, String text,
                                    List<String> reasons, String followUp, WithdrawalPlan withdrawal, FundingReport report,
                                    InvestmentPlan investment) {
        return new AskAnswer(question, intent, amount, months, text, reasons, followUp, withdrawal, report, investment, null,
                false, Disclosures.GENERAL);
    }
}
