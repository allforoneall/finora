package com.mark1.tax.planner;

import com.mark1.tax.planner.ai.QuestionParser;
import com.mark1.tax.planner.ai.QuestionParser.Intent;
import com.mark1.tax.planner.invest.InvestRequest;
import com.mark1.tax.planner.invest.InvestmentPlan;
import com.mark1.tax.planner.invest.InvestmentPlanner;
import com.mark1.tax.planner.loan.FundingPlanner;
import com.mark1.tax.planner.loan.FundingReport;
import com.mark1.tax.planner.loan.FundingRequest;
import com.mark1.tax.planner.loan.LoanMath;
import com.mark1.tax.planner.market.AmfiNavService;
import com.mark1.tax.planner.portfolio.HoldingKind;
import com.mark1.tax.planner.portfolio.Portfolio;
import com.mark1.tax.planner.portfolio.Portfolio.Finances;
import com.mark1.tax.planner.portfolio.Portfolio.Holding;
import com.mark1.tax.planner.portfolio.Portfolio.Lot;
import com.mark1.tax.planner.portfolio.Portfolio.RiskLevel;
import com.mark1.tax.planner.tax.CapitalGainsCalculator;
import com.mark1.tax.planner.tax.CapitalGainsCalculator.CapitalGainsTax;
import com.mark1.tax.planner.tax.GainBucket;
import com.mark1.tax.planner.tax.SaleSimulator;
import com.mark1.tax.planner.tax.SaleSimulator.LotSale;
import com.mark1.tax.planner.withdraw.WithdrawalPlan;
import com.mark1.tax.planner.withdraw.WithdrawalPlanner;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PlannerEnginesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 16);
    private final PlannerRules rules = new PlannerRules();
    private final SaleSimulator simulator = new SaleSimulator(rules);
    private final CapitalGainsCalculator gains = new CapitalGainsCalculator(rules);
    private final WithdrawalPlanner withdrawals = new WithdrawalPlanner(simulator, gains);
    private final FundingPlanner funding = new FundingPlanner(rules, withdrawals);
    private final InvestmentPlanner investments = new InvestmentPlanner(rules);

    private static BigDecimal d(String value) {
        return new BigDecimal(value);
    }

    private static Holding holding(String id, HoldingKind kind, String price, Lot... lots) {
        return new Holding(id, kind, id, null, null, d(price), TODAY, null, null, null, null, List.of(lots));
    }

    private static Lot lot(String units, String price, LocalDate date) {
        return new Lot(d(units), d(price), date, null);
    }

    private static PlannerContext context(Portfolio portfolio) {
        return new PlannerContext(portfolio, TODAY, "2026-27", d("30"), false, d("125000"), List.of(), List.of());
    }

    @Test
    void holdingPeriodsFollowTheAssetKind() {
        LocalDate bought = LocalDate.of(2025, 11, 16);
        assertThat(simulator.bucket(HoldingKind.STOCK, bought, TODAY)).isEqualTo(GainBucket.EQUITY_SHORT);
        assertThat(simulator.bucket(HoldingKind.STOCK, bought, TODAY.plusDays(1))).isEqualTo(GainBucket.EQUITY_LONG);
        assertThat(simulator.bucket(HoldingKind.GOLD_ETF, bought, TODAY.plusDays(1))).isEqualTo(GainBucket.OTHER_LONG);
        assertThat(simulator.bucket(HoldingKind.OTHER_FUND, bought, TODAY.plusDays(1))).isEqualTo(GainBucket.SLAB);
        assertThat(simulator.bucket(HoldingKind.DEBT_FUND, LocalDate.of(2020, 1, 1), TODAY)).isEqualTo(GainBucket.OTHER_LONG);
        assertThat(simulator.bucket(HoldingKind.DEBT_FUND, LocalDate.of(2023, 4, 1), TODAY)).isEqualTo(GainBucket.SLAB);
    }

    @Test
    void longTermEquityUsesTheExemptionAndLossesSetOff() {
        Holding fund = holding("F", HoldingKind.EQUITY_FUND, "200", lot("2000", "100", LocalDate.of(2023, 1, 1)));
        LotSale longGain = simulator.lotSale(fund, fund.lots().get(0), d("2000"), TODAY);
        assertThat(longGain.gain()).isEqualByComparingTo("200000");
        assertThat(longGain.bucket()).isEqualTo(GainBucket.EQUITY_LONG);

        CapitalGainsTax tax = gains.tax(List.of(longGain), d("30"), d("125000"));
        // (200000 - 125000) x 12.5% x 1.04
        assertThat(tax.exemptionUsed()).isEqualByComparingTo("125000");
        assertThat(tax.tax()).isEqualByComparingTo("9750");

        Holding loser = holding("L", HoldingKind.STOCK, "50", lot("1000", "100", TODAY.minusMonths(3)));
        LotSale shortLoss = simulator.lotSale(loser, loser.lots().get(0), d("1000"), TODAY);
        CapitalGainsTax withLoss = gains.tax(List.of(longGain, shortLoss), d("30"), d("125000"));
        // the 50000 short-term loss comes off the 75000 left after the exemption
        assertThat(withLoss.tax()).isEqualByComparingTo("3250");
    }

    @Test
    void grandfatheredCostUsesTheJanuary2018Price() {
        Holding old = new Holding("G", HoldingKind.STOCK, "G", null, null, d("300"), TODAY, null, null, null, null,
                List.of(new Lot(d("10"), d("100"), LocalDate.of(2017, 6, 1), d("250"))));
        LotSale sale = simulator.lotSale(old, old.lots().get(0), d("10"), TODAY);
        assertThat(sale.gain()).isEqualByComparingTo("500");
    }

    @Test
    void cheapestWithdrawalSellsTaxFreeGainsAndAvoidsShortTerm() {
        Holding oldFund = holding("old", HoldingKind.EQUITY_FUND, "150", lot("2000", "100", LocalDate.of(2022, 1, 1)));
        Holding newStock = holding("new", HoldingKind.STOCK, "150", lot("2000", "100", TODAY.minusMonths(4)));
        Portfolio portfolio = new Portfolio(List.of(newStock, oldFund), Finances.none());

        WithdrawalPlan plan = withdrawals.plan(context(portfolio), d("100000"));

        WithdrawalPlan.Strategy best = plan.strategies().stream().filter(s -> s.id().equals(plan.recommended())).findFirst().orElseThrow();
        assertThat(best.netReceived()).isGreaterThanOrEqualTo(d("100000"));
        assertThat(best.tax()).isEqualByComparingTo("0");
        assertThat(best.legs()).extracting(WithdrawalPlan.Leg::holdingId).containsExactly("old");
        assertThat(plan.strategies()).allSatisfy(s -> assertThat(s.totalCost()).isGreaterThanOrEqualTo(best.totalCost()));
    }

    @Test
    void emiMatchesTheStandardFormula() {
        // 1 lakh at 12% for 12 months
        assertThat(LoanMath.emi(d("100000"), d("12"), 12)).isEqualByComparingTo("8884.88");
    }

    @Test
    void fundingComparesLoansAndSalesWithoutPresumingEither() {
        Holding fund = holding("fund", HoldingKind.EQUITY_FUND, "100", lot("10000", "40", LocalDate.of(2020, 1, 1)));
        Finances finances = new Finances(d("150000"), d("60000"), d("400000"), BigDecimal.ZERO, RiskLevel.MODERATE,
                null, null, null, null);
        FundingReport report = funding.plan(context(new Portfolio(List.of(fund), finances)),
                new FundingRequest(d("200000"), "car", 12, null, null, null, null));

        assertThat(report.options()).extracting(FundingReport.Option::id)
                .contains("personal-loan", "loan-against-funds", "sell-funds");
        assertThat(report.options().stream().filter(o -> o.id().equals("loan-against-shares")).findFirst())
                .hasValueSatisfying(o -> assertThat(o.available()).isFalse());
        FundingReport.Option personal = report.options().stream().filter(o -> o.id().equals("personal-loan")).findFirst().orElseThrow();
        FundingReport.Option secured = report.options().stream().filter(o -> o.id().equals("loan-against-funds")).findFirst().orElseThrow();
        assertThat(personal.amountReceived()).isGreaterThanOrEqualTo(d("200000"));
        assertThat(secured.interest()).isLessThan(personal.interest());
        assertThat(report.recommended()).isNotNull();
        FundingReport.Option best = report.options().stream().filter(o -> o.id().equals(report.recommended())).findFirst().orElseThrow();
        assertThat(best.available()).isTrue();
        assertThat(report.options().stream().filter(FundingReport.Option::available)
                .filter(o -> o.risk() != FundingReport.Risk.HIGH))
                .allSatisfy(o -> assertThat(o.costToday()).isGreaterThanOrEqualTo(best.costToday()));
    }

    @Test
    void shortHorizonsStayOutOfEquity() {
        InvestmentPlan plan = investments.plan(context(Portfolio.empty()), new InvestRequest(d("300000"), 8, null, RiskLevel.HIGH, false));
        assertThat(plan.allocation()).noneMatch(a -> a.assetId().startsWith("EQUITY"));
        assertThat(plan.allocation().stream().map(InvestmentPlan.Allocation::amount).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("300000");
    }

    @Test
    void longHorizonsAddEquityByRiskAndCompleteTheEmergencyFundFirst() {
        Finances finances = new Finances(d("100000"), d("50000"), d("100000"), null, null, null, null, null, null);
        InvestmentPlan plan = investments.plan(context(new Portfolio(List.of(), finances)),
                new InvestRequest(d("1000000"), 120, "retirement", RiskLevel.MODERATE, false));

        assertThat(plan.emergencyFirst()).isEqualByComparingTo("200000");
        BigDecimal equity = plan.allocation().stream().filter(a -> a.assetId().startsWith("EQUITY"))
                .map(InvestmentPlan.Allocation::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        // 65% of the 8 lakh left after the emergency fund
        assertThat(equity).isEqualByComparingTo("520000");
        assertThat(plan.projections()).hasSize(3);
        assertThat(plan.projections().get(0).afterTax()).isLessThan(plan.projections().get(2).afterTax());
        assertThat(plan.staggered()).isNotNull();
        assertThat(plan.alternatives()).extracting(InvestmentPlan.Alternative::title).contains("Fixed deposits only", "Play it safer", "Aim higher");
        BigDecimal planModerate = plan.projections().get(1).afterTax();
        assertThat(plan.alternatives().stream().filter(a -> a.title().equals("Play it safer")).findFirst().orElseThrow().moderateValue())
                .isLessThan(planModerate);
        assertThat(plan.alternatives().stream().filter(a -> a.title().equals("Aim higher")).findFirst().orElseThrow().moderateValue())
                .isGreaterThan(planModerate);
    }

    @Test
    void questionsAreParsedIntoIntentAmountAndDuration() {
        QuestionParser.Parsed a = QuestionParser.parse("I need 5 lakh for a car in 18 months");
        assertThat(a.intent()).isEqualTo(Intent.NEED_MONEY);
        assertThat(a.amount()).isEqualByComparingTo("500000");
        assertThat(a.months()).isEqualTo(18);

        QuestionParser.Parsed b = QuestionParser.parse("Where should I invest ₹2,50,000 for 5 years?");
        assertThat(b.intent()).isEqualTo(Intent.INVEST);
        assertThat(b.amount()).isEqualByComparingTo("250000");
        assertThat(b.months()).isEqualTo(60);

        QuestionParser.Parsed c = QuestionParser.parse("withdraw 50k with least tax");
        assertThat(c.intent()).isEqualTo(Intent.WITHDRAW);
        assertThat(c.amount()).isEqualByComparingTo("50000");

        assertThat(QuestionParser.parse("What is LTCG?").intent()).isEqualTo(Intent.EXPLAIN);
        assertThat(QuestionParser.parse("invest 1.5 crore").amount()).isEqualByComparingTo("15000000");
    }

    @Test
    void amfiFileIsParsed() {
        String file = """
                Scheme Code;ISIN Div Payout/ ISIN Growth;ISIN Div Reinvestment;Scheme Name;Net Asset Value;Date

                Open Ended Schemes(Equity Scheme - Large Cap Fund)

                Some Mutual Fund

                120716;INF789F1AUV2;-;UTI Nifty 50 Index Fund - Direct Plan - Growth Option;172.5310;14-Nov-2026
                100001;INF000000001;-;Wound Up Fund;N.A.;14-Nov-2026
                135762;INF846K01WO1;-;Axis Children's Fund;Direct Plan;Growth Option;31.1190;16-Nov-2026
                """;
        List<AmfiNavService.FundNav> funds = AmfiNavService.parse(file);
        assertThat(funds).hasSize(2);
        assertThat(funds.get(1).name()).isEqualTo("Axis Children's Fund - Direct Plan - Growth Option");
        assertThat(funds.get(1).nav()).isEqualByComparingTo("31.1190");
        assertThat(funds.get(0).code()).isEqualTo("120716");
        assertThat(funds.get(0).category()).isEqualTo("Equity Scheme - Large Cap Fund");
        assertThat(funds.get(0).nav()).isEqualByComparingTo("172.5310");
        assertThat(funds.get(0).date()).isEqualTo(LocalDate.of(2026, 11, 14));
    }
}
