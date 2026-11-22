package com.mark1.tax.planner.loan;

import com.mark1.tax.engine.Money;
import com.mark1.tax.planner.DataPoint;
import com.mark1.tax.planner.Disclosures;
import com.mark1.tax.planner.PlannerContext;
import com.mark1.tax.planner.PlannerRules;
import com.mark1.tax.planner.PlannerRules.Scenario;
import com.mark1.tax.planner.loan.FundingReport.Kind;
import com.mark1.tax.planner.loan.FundingReport.Option;
import com.mark1.tax.planner.loan.FundingReport.Part;
import com.mark1.tax.planner.loan.FundingReport.Risk;
import com.mark1.tax.planner.portfolio.HoldingKind;
import com.mark1.tax.planner.portfolio.Portfolio.Finances;
import com.mark1.tax.planner.portfolio.Portfolio.Holding;
import com.mark1.tax.planner.withdraw.WithdrawalPlan.Strategy;
import com.mark1.tax.planner.withdraw.WithdrawalPlanner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Compares borrowing with selling, and mixes of both, for a one-off need. Options are ranked by their cost in
 * today's money at a cautious portfolio return: borrowing to stay invested only pays if investments earn more than
 * the loan costs, which is never certain.
 */
@Component
public class FundingPlanner {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    /** Lenders usually decline when all EMIs exceed about half of monthly income. */
    private static final BigDecimal FOIR_LIMIT = new BigDecimal("0.5");
    private static final BigDecimal MIN_PART = new BigDecimal("1000");

    private final PlannerRules rules;
    private final WithdrawalPlanner withdrawals;

    public FundingPlanner(PlannerRules rules, WithdrawalPlanner withdrawals) {
        this.rules = rules;
        this.withdrawals = withdrawals;
    }

    public FundingReport plan(PlannerContext ctx, FundingRequest request) {
        BigDecimal need = request.amount();
        int months = request.tenureMonths();
        List<Holding> holdings = ctx.portfolio().holdings().stream().filter(h -> h.value().signum() > 0).toList();
        List<Holding> sellable = holdings.stream().filter(h -> !h.kept()).toList();
        Growth growth = growth(holdings);
        List<String> warnings = new ArrayList<>(ctx.warnings());
        Finances finances = ctx.portfolio().finances();
        if (finances.monthlyIncome() == null) {
            warnings.add("Add your monthly income and expenses to check whether an EMI fits your budget.");
        }

        PlannerRules.Loans norms = rules.loans();
        Rate personalRate = rate(request.personalLoanRate(), norms.personal().ratePercent());
        Rate personalFee = rate(request.personalLoanFeePercent(), norms.personal().processingFeePercent());
        Rate fundRate = rate(request.fundLoanRate(), norms.againstFunds().ratePercent());
        Rate shareRate = rate(request.shareLoanRate(), norms.againstShares().ratePercent());
        BigDecimal fundLimit = limit(holdings, HoldingKind::mutualFund, norms.againstFunds());
        BigDecimal shareLimit = limit(holdings, HoldingKind::exchangeTraded, norms.againstShares());
        BigDecimal fundCollateral = collateral(holdings, HoldingKind::mutualFund);
        BigDecimal shareCollateral = collateral(holdings, HoldingKind::exchangeTraded);

        Loan personal = loan(need, personalRate, personalFee.value(), months, null, null, growth, finances);
        Loan fundLoan = loan(need, fundRate, norms.againstFunds().processingFeePercent(), months, fundLimit, fundCollateral, growth, finances);
        Loan shareLoan = loan(need, shareRate, norms.againstShares().processingFeePercent(), months, shareLimit, shareCollateral, growth, finances);

        List<Option> options = new ArrayList<>();
        options.add(loanOption("personal-loan", Kind.PERSONAL_LOAN, "Personal loan", personal, personalFee.assumed(), growth, ctx,
                List.of("No collateral, but the highest rate of the loan options. Missing EMIs hurts your credit score.")));
        options.add(loanOption("loan-against-funds", Kind.LOAN_AGAINST_FUNDS, "Loan against mutual funds", fundLoan, false, growth, ctx,
                List.of("Your funds are pledged, not sold, so they keep growing. Only funds on the lender's approved list count.",
                        "Many lenders offer this as an overdraft where you pay interest only; it is compared here as an EMI loan over the same period.")));
        options.add(loanOption("loan-against-shares", Kind.LOAN_AGAINST_SHARES, "Loan against shares", shareLoan, false, growth, ctx,
                List.of("Shares and ETFs are pledged. If prices fall, the lender can ask for more collateral or sell pledged shares.")));

        options.add(saleOption("sell-funds", Kind.SELL_FUNDS, "Sell mutual funds",
                withdrawals.lowestCost(ctx, need, sellable, h -> h.kind().mutualFund()), growth, ctx, months));
        options.add(saleOption("sell-stocks", Kind.SELL_STOCKS, "Sell shares and ETFs",
                withdrawals.lowestCost(ctx, need, sellable, h -> h.kind().exchangeTraded()), growth, ctx, months));
        Strategy anySale = withdrawals.lowestCost(ctx, need, sellable, h -> true);
        if (anySale.covers() && anySale.legs().stream().map(l -> l.kind().mutualFund()).distinct().count() > 1) {
            options.add(saleOption("sell-mixed", Kind.COMBINATION, "Sell funds and shares", anySale, growth, ctx, months));
        }

        combinations(ctx, need, months, sellable, growth, finances, personalRate, personalFee.value(),
                fundRate, fundLimit, fundCollateral, shareRate, shareLimit, shareCollateral).forEach(options::add);

        Option best = options.stream().filter(Option::available).filter(o -> o.risk() != Risk.HIGH)
                .min(Comparator.comparing(Option::costToday))
                .or(() -> options.stream().filter(Option::available).min(Comparator.comparing(Option::costToday)))
                .orElse(null);
        List<Option> ordered = options.stream()
                .sorted(Comparator.comparing((Option o) -> !o.available()).thenComparing(o -> o == best ? 0 : 1)
                        .thenComparing(Option::costToday))
                .toList();

        List<DataPoint> sources = new ArrayList<>(ctx.sources());
        sources.add(DataPoint.reference("Loan rates, fees and LTV limits", personalRate.assumed() ? "Assumed" : "Partly entered by you",
                norms.source(), rules.reviewedOn(), ctx.today()));
        sources.add(DataPoint.reference("Portfolio return scenarios",
                growth.cautious().stripTrailingZeros().toPlainString() + "% cautious, " + growth.moderate().stripTrailingZeros().toPlainString() + "% moderate",
                rules.assetSource(), rules.reviewedOn(), ctx.today()));

        String summary;
        List<String> reasons = new ArrayList<>();
        if (best == null) {
            summary = "None of the options can raise " + Money.format(need) + " with what you've entered.";
        } else {
            summary = best.title() + " looks the most cost-effective way to get " + Money.format(need) + ". "
                    + costSentence(best.costToday()) + " over " + months + " months, assuming cautious returns.";
            reasons.addAll(reasons(best, ordered, growth, months));
        }
        return new FundingReport(need, request.purpose(), months, growth.cautious(), growth.moderate(),
                best == null ? null : best.id(), summary, reasons, ordered, warnings, sources,
                Disclosures.GENERAL + " " + Disclosures.LOANS);
    }

    private List<Option> combinations(PlannerContext ctx, BigDecimal need, int months, List<Holding> sellable, Growth growth,
                                      Finances finances, Rate personalRate, BigDecimal personalFee,
                                      Rate fundRate, BigDecimal fundLimit, BigDecimal fundCollateral,
                                      Rate shareRate, BigDecimal shareLimit, BigDecimal shareCollateral) {
        List<Option> combos = new ArrayList<>();
        Strategy taxFree = withdrawals.taxFreeOnly(ctx, need, sellable);
        BigDecimal raised = taxFree.netReceived();
        if (raised.compareTo(MIN_PART) >= 0 && raised.compareTo(need.subtract(MIN_PART)) < 0) {
            cheapestLoan(need.subtract(raised), months, growth, finances, personalRate, personalFee, fundRate, fundLimit,
                    fundCollateral, shareRate, shareLimit, shareCollateral)
                    .ifPresent(loan -> combos.add(combo("tax-free-plus-loan", "Tax-free selling, then borrow the rest", taxFree, loan, growth, ctx, months,
                            "Sells only units with no tax or exit load, and borrows the remaining amount.")));
        }
        Strategy half = withdrawals.lowestCost(ctx, need.divide(new BigDecimal("2"), 0, RoundingMode.HALF_UP), sellable, h -> true);
        if (half.covers()) {
            cheapestLoan(need.subtract(half.netReceived()), months, growth, finances, null, personalFee, fundRate, fundLimit,
                    fundCollateral, shareRate, shareLimit, shareCollateral)
                    .ifPresent(loan -> combos.add(combo("half-and-half", "Sell half, borrow half against investments", half, loan, growth, ctx, months,
                            "Spreads the cost between tax now and interest later, and keeps a smaller loan.")));
        }
        return combos;
    }

    /** {@code personalRate} null leaves the personal loan out, for mixes meant to use secured borrowing only. */
    private Optional<NamedLoan> cheapestLoan(BigDecimal amount, int months, Growth growth, Finances finances,
                                             Rate personalRate, BigDecimal personalFee,
                                             Rate fundRate, BigDecimal fundLimit, BigDecimal fundCollateral,
                                             Rate shareRate, BigDecimal shareLimit, BigDecimal shareCollateral) {
        PlannerRules.Loans norms = rules.loans();
        Stream<NamedLoan> loans = Stream.of(
                new NamedLoan("Loan against mutual funds", loan(amount, fundRate, norms.againstFunds().processingFeePercent(), months, fundLimit, fundCollateral, growth, finances)),
                new NamedLoan("Loan against shares", loan(amount, shareRate, norms.againstShares().processingFeePercent(), months, shareLimit, shareCollateral, growth, finances)));
        if (personalRate != null) {
            loans = Stream.concat(loans, Stream.of(new NamedLoan("Personal loan", loan(amount, personalRate, personalFee, months, null, null, growth, finances))));
        }
        return loans.filter(l -> l.loan().available()).min(Comparator.comparing(l -> l.loan().costToday()));
    }

    private Option combo(String id, String title, Strategy sale, NamedLoan named, Growth growth, PlannerContext ctx, int months, String note) {
        Loan loan = named.loan();
        BigDecimal value = ctx.portfolio().value();
        BigDecimal saleCost = sale.totalCost();
        Risk risk = loan.risk();
        List<String> notes = new ArrayList<>(List.of(note));
        notes.addAll(loan.notes());
        return new Option(id, Kind.COMBINATION, title, true, null,
                sale.netReceived().add(loan.received()), loan.borrowed(), loan.rate().value(), loan.rate().assumed(),
                loan.interest(), sale.tax(), loan.fees(), sale.exitLoad().add(sale.charges()), loan.emi(),
                loan.collateral(), loan.marginCallFall(), risk, loan.riskNote(),
                sale.grossSale(), growthGivenUp(sale.grossSale(), growth, months),
                Money.roundRupee(LoanMath.grow(value.subtract(sale.grossSale()), growth.moderateMonthly(), months)),
                Money.roundRupee(saleCost.add(loan.interest()).add(loan.fees())),
                Money.roundRupee(saleCost.add(loan.costToday())), Money.roundRupee(saleCost.add(loan.costTodayModerate())),
                List.of(new Part("Sell investments", sale.netReceived()), new Part(named.label(), loan.received())),
                sale.legs(), notes);
    }

    private Option loanOption(String id, Kind kind, String title, Loan loan, boolean feeAssumed, Growth growth, PlannerContext ctx, List<String> extra) {
        BigDecimal value = ctx.portfolio().value();
        List<String> notes = new ArrayList<>(loan.notes());
        notes.addAll(extra);
        if (loan.rate().assumed() || feeAssumed) {
            notes.add(0, "Rate " + (feeAssumed ? "and fee are" : "is") + " an assumption, not a quote. Enter your lender's offer for a real comparison.");
        }
        return new Option(id, kind, title, loan.available(), loan.unavailableReason(), loan.received(), loan.borrowed(),
                loan.rate().value(), loan.rate().assumed(), loan.interest(), Money.ZERO, loan.fees(), Money.ZERO, loan.emi(),
                loan.collateral(), loan.marginCallFall(), loan.risk(), loan.riskNote(), Money.ZERO, Money.ZERO,
                Money.roundRupee(LoanMath.grow(value, growth.moderateMonthly(), loan.months())),
                Money.roundRupee(loan.interest().add(loan.fees())), loan.costToday(), loan.costTodayModerate(),
                List.of(new Part(title, loan.received())), List.of(), notes);
    }

    private Option saleOption(String id, Kind kind, String title, Strategy sale, Growth growth, PlannerContext ctx, int months) {
        BigDecimal value = ctx.portfolio().value();
        boolean available = sale.covers();
        String reason = available ? null : sale.legs().isEmpty()
                ? "You have no holdings of this kind that you haven't marked to keep."
                : "These holdings raise only " + Money.format(sale.netReceived()) + " after charges.";
        List<String> notes = new ArrayList<>();
        notes.add("Tax is paid with your return or as advance tax, not deducted from the sale.");
        if (sale.shortTermGain().signum() > 0) {
            notes.add("Includes short-term gains of " + Money.format(sale.shortTermGain()) + ", taxed at the higher short-term rate.");
        }
        return new Option(id, kind, title, available, reason, sale.netReceived(), Money.ZERO, null, false, Money.ZERO,
                sale.tax(), Money.ZERO, sale.exitLoad().add(sale.charges()), Money.ZERO, Money.ZERO, null, Risk.LOW,
                "No debt. What you sell stops growing, and buying back later costs charges and restarts the holding period.",
                sale.grossSale(), growthGivenUp(sale.grossSale(), growth, months),
                Money.roundRupee(LoanMath.grow(value.subtract(sale.grossSale()), growth.moderateMonthly(), months)),
                sale.totalCost(), available ? sale.totalCost() : Money.ZERO, available ? sale.totalCost() : Money.ZERO,
                List.of(new Part(title, sale.netReceived())), sale.legs(), notes);
    }

    /**
     * Borrows enough that {@code amount} is left after the processing fee and its GST.
     *
     * @param limit      the most the pledged holdings support; null for an unsecured loan
     * @param collateral value of the holdings that would be pledged
     */
    private Loan loan(BigDecimal amount, Rate rate, BigDecimal feePercent, int months, BigDecimal limit, BigDecimal collateral,
                      Growth growth, Finances finances) {
        BigDecimal feeShare = feePercent.multiply(BigDecimal.ONE.add(rules.charges().gstPercent().divide(HUNDRED)))
                .divide(HUNDRED, 8, RoundingMode.HALF_UP);
        BigDecimal borrowed = amount.divide(BigDecimal.ONE.subtract(feeShare), 0, RoundingMode.CEILING);
        List<String> notes = new ArrayList<>();
        if (limit != null && borrowed.compareTo(limit) > 0) {
            String reason = limit.signum() == 0 ? "You have no holdings that this kind of loan accepts."
                    : "Your holdings support a loan of about " + Money.format(limit) + " at most.";
            return Loan.unavailable(rate, months, reason);
        }
        BigDecimal emi = LoanMath.emi(borrowed, rate.value(), months);
        BigDecimal interest = Money.roundRupee(emi.multiply(BigDecimal.valueOf(months)).subtract(borrowed));
        BigDecimal fees = Money.roundRupee(borrowed.subtract(amount));
        BigDecimal cost = Money.roundRupee(LoanMath.presentValueOfPayments(emi, growth.cautiousMonthly(), months).subtract(amount));
        BigDecimal costModerate = Money.roundRupee(LoanMath.presentValueOfPayments(emi, growth.moderateMonthly(), months).subtract(amount));

        Risk risk = Risk.LOW;
        String riskNote = "Unsecured: your investments aren't at stake, but missed EMIs hurt your credit score.";
        BigDecimal fall = null;
        if (limit != null) {
            fall = BigDecimal.ONE.subtract(borrowed.divide(limit, 6, RoundingMode.HALF_UP)).multiply(HUNDRED).setScale(0, RoundingMode.DOWN);
            risk = fall.compareTo(new BigDecimal("25")) < 0 ? Risk.HIGH : fall.compareTo(new BigDecimal("40")) < 0 ? Risk.MEDIUM : Risk.LOW;
            riskNote = "If pledged holdings fall about " + fall.toPlainString() + "%, the lender asks for more collateral or a part-payment, "
                    + "and can sell pledged units if you don't.";
        }
        BigDecimal income = finances.monthlyIncome();
        if (income != null && income.signum() > 0) {
            BigDecimal existing = Money.nz(finances.existingEmis());
            BigDecimal ratio = existing.add(emi).divide(income, 4, RoundingMode.HALF_UP);
            if (finances.monthlyExpenses() != null) {
                BigDecimal spare = income.subtract(finances.monthlyExpenses()).subtract(existing);
                if (emi.compareTo(spare) > 0) {
                    risk = Risk.HIGH;
                    notes.add("The EMI of " + Money.format(emi) + " is more than the " + Money.format(spare.max(BigDecimal.ZERO))
                            + " you have left each month.");
                }
            }
            if (ratio.compareTo(FOIR_LIMIT) > 0) {
                if (risk != Risk.HIGH) {
                    risk = Risk.MEDIUM;
                }
                notes.add("All your EMIs would take " + ratio.multiply(HUNDRED).setScale(0, RoundingMode.HALF_UP)
                        + "% of your income; lenders often decline above 50%.");
            }
        }
        return new Loan(true, null, rate, months, amount, borrowed, Money.roundRupee(emi), interest, fees,
                collateral == null ? Money.ZERO : Money.roundRupee(collateral), fall, risk, riskNote, cost, costModerate, notes);
    }

    private static BigDecimal growthGivenUp(BigDecimal sold, Growth growth, int months) {
        return Money.roundRupee(LoanMath.grow(sold, growth.moderateMonthly(), months).subtract(sold));
    }

    private static BigDecimal limit(List<Holding> holdings, java.util.function.Predicate<HoldingKind> accepted, PlannerRules.LoanNorm norm) {
        return Money.roundRupee(holdings.stream().filter(h -> accepted.test(h.kind()))
                .map(h -> h.value().multiply(h.kind() == HoldingKind.DEBT_FUND ? norm.debtLtvPercent() : norm.equityLtvPercent()).divide(HUNDRED))
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private static BigDecimal collateral(List<Holding> holdings, java.util.function.Predicate<HoldingKind> accepted) {
        return holdings.stream().filter(h -> accepted.test(h.kind())).map(Holding::value).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Value-weighted yearly return of the portfolio, or deposit rates if there are no holdings. */
    private Growth growth(List<Holding> holdings) {
        BigDecimal total = holdings.stream().map(Holding::value).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.signum() == 0) {
            PlannerRules.AssetClass fd = rules.asset("FD");
            return new Growth(fd.returnFor(Scenario.CONSERVATIVE), fd.returnFor(Scenario.MODERATE));
        }
        BigDecimal cautious = BigDecimal.ZERO;
        BigDecimal moderate = BigDecimal.ZERO;
        for (Holding holding : holdings) {
            PlannerRules.AssetClass asset = rules.growthOf(holding.kind());
            cautious = cautious.add(holding.value().multiply(asset.returnFor(Scenario.CONSERVATIVE)));
            moderate = moderate.add(holding.value().multiply(asset.returnFor(Scenario.MODERATE)));
        }
        return new Growth(cautious.divide(total, 1, RoundingMode.HALF_UP), moderate.divide(total, 1, RoundingMode.HALF_UP));
    }

    private static String costSentence(BigDecimal cost) {
        return cost.signum() >= 0
                ? "It costs about " + Money.format(cost) + " on top of the money itself, in today's rupees,"
                : "Keeping your investments growing is expected to more than cover its interest, by about " + Money.format(cost.negate()) + ",";
    }

    private static List<String> reasons(Option best, List<Option> ordered, Growth growth, int months) {
        List<String> reasons = new ArrayList<>();
        ordered.stream().filter(Option::available).filter(o -> o != best).findFirst().ifPresent(next -> {
            BigDecimal gap = next.costToday().subtract(best.costToday());
            if (gap.signum() > 0) {
                reasons.add("About " + Money.format(gap) + " cheaper than the next best option, \"" + next.title() + "\".");
            }
        });
        ordered.stream().filter(Option::available).filter(o -> o.risk() != Risk.HIGH)
                .min(Comparator.comparing(Option::costTodayModerate))
                .filter(o -> o != best && best.costTodayModerate().subtract(o.costTodayModerate()).compareTo(MIN_PART) > 0)
                .ifPresent(o -> reasons.add("If your investments earn about " + growth.moderate().stripTrailingZeros().toPlainString()
                        + "% a year instead, " + o.title().toLowerCase() + " would come out about "
                        + Money.format(best.costTodayModerate().subtract(o.costTodayModerate())) + " ahead. That depends on markets doing well."));
        if (best.risk() != Risk.LOW && best.riskNote() != null) {
            reasons.add(best.riskNote());
        }
        if (best.emi().signum() > 0) {
            reasons.add("You would pay an EMI of " + Money.format(best.emi()) + " a month for " + months + " months.");
        }
        return reasons;
    }

    private static Rate rate(BigDecimal entered, BigDecimal assumed) {
        return entered != null ? new Rate(entered, false) : new Rate(assumed, true);
    }

    private record Rate(BigDecimal value, boolean assumed) {
    }

    private record Growth(BigDecimal cautious, BigDecimal moderate) {

        BigDecimal cautiousMonthly() {
            return LoanMath.monthlyFromYearly(cautious);
        }

        BigDecimal moderateMonthly() {
            return LoanMath.monthlyFromYearly(moderate);
        }
    }

    private record NamedLoan(String label, Loan loan) {
    }

    private record Loan(boolean available, String unavailableReason, Rate rate, int months, BigDecimal received,
                        BigDecimal borrowed, BigDecimal emi, BigDecimal interest, BigDecimal fees, BigDecimal collateral,
                        BigDecimal marginCallFall, Risk risk, String riskNote, BigDecimal costToday,
                        BigDecimal costTodayModerate, List<String> notes) {

        static Loan unavailable(Rate rate, int months, String reason) {
            return new Loan(false, reason, rate, months, Money.ZERO, Money.ZERO, Money.ZERO, Money.ZERO, Money.ZERO,
                    Money.ZERO, null, Risk.LOW, null, Money.ZERO, Money.ZERO, List.of());
        }
    }
}
