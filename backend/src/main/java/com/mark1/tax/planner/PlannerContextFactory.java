package com.mark1.tax.planner;

import com.mark1.tax.engine.Income;
import com.mark1.tax.engine.Money;
import com.mark1.tax.engine.Regime;
import com.mark1.tax.engine.TaxCalculator;
import com.mark1.tax.engine.TaxComparison;
import com.mark1.tax.engine.TaxProfile;
import com.mark1.tax.planner.portfolio.Portfolio;
import com.mark1.tax.planner.portfolio.PortfolioService;
import com.mark1.tax.profile.ProfileService;
import com.mark1.tax.rules.TaxRules;
import com.mark1.tax.rules.TaxRulesCatalog;
import com.mark1.tax.rules.TaxYearDates;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Component
public class PlannerContextFactory {

    private static final List<Integer> SLABS = List.of(0, 5, 10, 15, 20, 25, 30);
    private static final BigDecimal ASSUMED_SLAB = new BigDecimal("30");
    private static final BigDecimal STEP = new BigDecimal("100000");
    /** Surcharge starts above ₹50 lakh; the planners leave it out. */
    private static final BigDecimal SURCHARGE_FROM = new BigDecimal("5000000");

    private final PortfolioService portfolios;
    private final ProfileService profiles;
    private final TaxRulesCatalog taxRules;
    private final TaxCalculator calculator;
    private final PlannerRules rules;
    private final Clock clock;

    public PlannerContextFactory(PortfolioService portfolios, ProfileService profiles, TaxRulesCatalog taxRules,
                                 TaxCalculator calculator, PlannerRules rules, Optional<Clock> clock) {
        this.portfolios = portfolios;
        this.profiles = profiles;
        this.taxRules = taxRules;
        this.calculator = calculator;
        this.rules = rules;
        this.clock = clock.orElse(Clock.systemDefaultZone());
    }

    public PlannerContext forUser(Long userId) {
        return build(portfolios.get(userId).portfolio(), userId);
    }

    /** {@code userId} may be null, e.g. in tests; the slab rate then comes only from the portfolio. */
    public PlannerContext build(Portfolio portfolio, Long userId) {
        LocalDate today = LocalDate.now(clock);
        String year = currentYear(today);
        List<DataPoint> sources = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        Portfolio.Finances finances = portfolio.finances();

        BigDecimal slab = finances.slabRatePercent();
        boolean assumed = false;
        String slabSource = "Entered by you";
        if (slab == null && userId != null && year != null) {
            Optional<BigDecimal> fromProfile = profiles.find(userId, year).map(view -> marginalRate(view.profile(), taxRules.require(year)));
            if (fromProfile.isPresent()) {
                slab = fromProfile.get();
                slabSource = "Worked out from your saved " + taxRules.require(year).displayName() + " income";
            }
        }
        if (slab == null) {
            slab = ASSUMED_SLAB;
            assumed = true;
            slabSource = "Assumed (highest slab), because your income isn't saved";
            warnings.add("Your income tax slab isn't known, so gains taxed at slab rates use 30%. Add your income under "
                    + "Income & deductions, or enter your slab rate, for a closer estimate.");
        }
        sources.add(new DataPoint("Your slab rate", slab.stripTrailingZeros().toPlainString() + "%", slabSource, today,
                assumed ? DataPoint.Freshness.UNKNOWN : DataPoint.Freshness.CURRENT));
        if (finances.monthlyIncome() != null && finances.monthlyIncome().multiply(new BigDecimal("12")).compareTo(SURCHARGE_FROM) > 0) {
            warnings.add("With income above ₹50 lakh a year, surcharge adds to the tax shown here.");
        }

        BigDecimal exemption = rules.capitalGains().equityLongTermExemption();
        BigDecimal booked = Money.nz(finances.ltcgBookedThisYear());
        BigDecimal exemptionLeft = exemption.subtract(booked).max(BigDecimal.ZERO);
        sources.add(DataPoint.reference("Tax-free equity long-term gains each year", Money.format(exemption),
                rules.capitalGains().source(), rules.reviewedOn(), today));
        if (finances.ltcgBookedThisYear() == null) {
            warnings.add("If you have already sold equity at a long-term gain this tax year, enter it: it uses up the "
                    + "₹1.25 lakh tax-free limit.");
        }

        for (Portfolio.Holding holding : portfolio.holdings()) {
            String source = switch (holding.priceSource()) {
                case AMFI -> "AMFI daily NAV (amfiindia.com)";
                case STATEMENT -> "NAV on your account statement (CAS)";
                case MANUAL -> "Entered by you";
            };
            DataPoint price = DataPoint.price("Price of " + holding.name(), "₹" + holding.currentPrice().stripTrailingZeros().toPlainString(),
                    source, holding.priceAsOf(), today);
            sources.add(price);
            if (price.freshness() == DataPoint.Freshness.OUTDATED || price.freshness() == DataPoint.Freshness.UNKNOWN) {
                warnings.add("The price of " + holding.name() + " is " + (holding.priceAsOf() == null ? "undated" : "from " + holding.priceAsOf())
                        + ". Update it before acting on these numbers.");
            }
        }
        sources.add(DataPoint.reference("STT, exchange and SEBI charges", "From " + rules.charges().effectiveFrom(),
                rules.charges().source(), rules.reviewedOn(), today));
        return new PlannerContext(portfolio, today, year, slab, assumed, exemptionLeft, List.copyOf(sources), List.copyOf(warnings));
    }

    public PlannerRules rules() {
        return rules;
    }

    private String currentYear(LocalDate today) {
        return taxRules.all().keySet().stream()
                .filter(id -> TaxYearDates.contains(id, today))
                .findFirst()
                .orElseGet(() -> taxRules.all().keySet().stream().max(Comparator.naturalOrder()).orElse(null));
    }

    /** The slab, before cess, that the next ₹1 lakh of other income would be taxed at under the cheaper regime. */
    private BigDecimal marginalRate(TaxProfile profile, TaxRules rules) {
        TaxComparison base = calculator.compare(profile, rules);
        Regime regime = base.recommendedRegime();
        Income income = profile.income();
        Income more = new Income(income.salarySection17_1(), income.perquisites(), income.profitsInLieu(),
                income.salaryFromOtherEmployers(), income.basicPlusDa(), income.hraReceived(), income.rentPaid(),
                income.hraExemption(), income.ltaExemption(), income.otherExemptions(), income.professionalTax(),
                income.houseProperty(), income.housePropertyLetOut(), income.otherIncome().add(STEP));
        TaxComparison higher = calculator.compare(profile.withIncome(more), rules);
        BigDecimal before = regime == Regime.NEW ? base.newRegime().totalTaxLiability() : base.oldRegime().totalTaxLiability();
        BigDecimal after = regime == Regime.NEW ? higher.newRegime().totalTaxLiability() : higher.oldRegime().totalTaxLiability();
        BigDecimal percent = after.subtract(before).multiply(new BigDecimal("100"))
                .divide(STEP.multiply(BigDecimal.ONE.add(rules.cessRate())), 2, RoundingMode.HALF_UP);
        int closest = SLABS.stream().min(Comparator.comparing(slab -> percent.subtract(BigDecimal.valueOf(slab)).abs())).orElse(30);
        return BigDecimal.valueOf(closest);
    }
}
