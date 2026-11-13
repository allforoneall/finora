package com.mark1.tax.opportunity;

import com.mark1.tax.advisor.Recommendation;
import com.mark1.tax.advisor.RecommendationEngine;
import com.mark1.tax.engine.Deductions;
import com.mark1.tax.engine.Income;
import com.mark1.tax.engine.Money;
import com.mark1.tax.engine.Regime;
import com.mark1.tax.engine.TaxCalculator;
import com.mark1.tax.engine.TaxComparison;
import com.mark1.tax.engine.TaxProfile;
import com.mark1.tax.invoice.InvoiceCategory;
import com.mark1.tax.invoice.SavingsReport;
import com.mark1.tax.invoice.SavingsService;
import com.mark1.tax.rules.TaxRules;
import com.mark1.tax.rules.TaxRulesCatalog;
import com.mark1.tax.rules.TaxYearDates;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class OpportunityService {

    private static final LocalDate MEAL_RULE_2026 = LocalDate.of(2026, 4, 1);
    private static final int MEALS_PER_YEAR = 22 * 12;

    private final SavingsService savings;
    private final TaxCalculator calculator;
    private final RecommendationEngine advisor;
    private final TaxRulesCatalog catalog;
    private final BenefitCatalog benefits;

    public OpportunityService(SavingsService savings, TaxCalculator calculator, RecommendationEngine advisor,
                              TaxRulesCatalog catalog, BenefitCatalog benefits) {
        this.savings = savings;
        this.calculator = calculator;
        this.advisor = advisor;
        this.catalog = catalog;
        this.benefits = benefits;
    }

    @Transactional(readOnly = true)
    public OpportunityReport report(Long userId, String year) {
        TaxRules rules = catalog.require(year);
        SavingsReport savingsReport = savings.report(userId, year);
        TaxProfile profile = savingsReport.adjustedProfile();
        TaxComparison now = calculator.compare(profile, rules);
        Baseline base = new Baseline(now);
        TaxRules.Limits limits = rules.limits();
        Deductions d = profile.deductions();
        Income i = profile.income();
        List<Opportunity> items = new ArrayList<>();

        BigDecimal used80c = d.section80C().add(d.section80CCC()).add(d.section80CCD1());
        BigDecimal room80c = Money.max(Money.ZERO, limits.section80cCombined().subtract(used80c));
        if (room80c.signum() > 0) {
            items.add(opportunity(base, rules, "80c", rules.label("investments"), "Investments and payments",
                    "You have " + Money.format(room80c) + " of unused room under Section " + rules.label("investments") + ".",
                    room80c, false, InvoiceCategory.LIFE_INSURANCE,
                    List.of("Life insurance premium receipts", "Children's tuition fee receipts (tuition part only)",
                            "PPF, ELSS or 5-year tax-saver FD statements", "Home-loan principal certificate",
                            "Stamp duty and registration receipts (year of purchase)"),
                    profile.withDeductions(d.withSection80C(d.section80C().add(room80c)))));
        }

        BigDecimal roomNps = Money.max(Money.ZERO, limits.section80ccd1b().subtract(d.section80CCD1B()));
        if (roomNps.signum() > 0) {
            items.add(opportunity(base, rules, "80ccd1b", rules.label("nps") + "(1B)", "Your own NPS contribution",
                    "Up to " + Money.format(roomNps) + " more in NPS Tier I is deductible on top of Section " + rules.label("investments") + ". The money is locked until 60.",
                    roomNps, false, InvoiceCategory.NPS,
                    List.of("NPS contribution statement or receipt showing your PRAN"),
                    profile.withDeductions(d.withSection80CCD1B(d.section80CCD1B().add(roomNps)))));
        }

        BigDecimal selfLimit = d.selfSenior() ? limits.section80dSelfSenior() : limits.section80dSelf();
        if (!d.parentsCovered()) {
            BigDecimal roomSelf = Money.max(Money.ZERO, selfLimit.subtract(d.section80D()));
            if (roomSelf.signum() > 0) {
                items.add(opportunity(base, rules, "80d-self", rules.label("healthInsurance"), "Health insurance for your family",
                        "Premiums for you, your spouse and children are deductible up to " + Money.format(selfLimit)
                                + ", including up to " + Money.format(limits.preventiveCheckup()) + " of preventive check-ups.",
                        roomSelf, false, InvoiceCategory.HEALTH_INSURANCE_SELF,
                        List.of("Health insurance premium receipt", "Preventive health check-up bills"),
                        profile.withDeductions(d.withSection80D(d.section80D().add(roomSelf)))));
            }
            BigDecimal parentsLimit = limits.section80dParents();
            items.add(opportunity(base, rules, "80d-parents", rules.label("healthInsurance"), "Health insurance for your parents",
                    "A policy you pay for your parents adds up to " + Money.format(parentsLimit) + " ("
                            + Money.format(limits.section80dParentsSenior()) + " if they are 60 or older).",
                    parentsLimit, true, InvoiceCategory.HEALTH_INSURANCE_PARENTS,
                    List.of("Parents' health insurance premium receipt (paid by you, not in cash)"),
                    profile.withDeductions(withParents(d, d.section80D().add(parentsLimit)))));
        } else {
            BigDecimal limit = rules.section80dLimit(d.selfSenior(), true, d.parentsSenior());
            BigDecimal room = Money.max(Money.ZERO, limit.subtract(d.section80D()));
            if (room.signum() > 0) {
                items.add(opportunity(base, rules, "80d", rules.label("healthInsurance"), "Health insurance",
                        "You have " + Money.format(room) + " of unused health-insurance room for your family and parents.",
                        room, false, InvoiceCategory.HEALTH_INSURANCE_SELF,
                        List.of("Health insurance premium receipts", "Preventive health check-up bills"),
                        profile.withDeductions(d.withSection80D(d.section80D().add(room)))));
            }
        }

        if (i.hraReceived().signum() > 0 && i.rentPaid().signum() == 0 && i.hraExemption().signum() == 0
                && i.basicPlusDa().signum() > 0) {
            boolean metro = Boolean.TRUE.equals(profile.metro());
            BigDecimal cityLimit = Money.percent(i.basicPlusDa(), metro ? 50 : 40);
            BigDecimal fullExemption = Money.min(i.hraReceived(), cityLimit);
            BigDecimal rentNeeded = Money.roundRupee(fullExemption.add(Money.percent(i.basicPlusDa(), 10)));
            items.add(opportunity(base, rules, "hra", rules.label("hra"), "Rent you pay (HRA exemption)",
                    "Your salary includes HRA of " + Money.format(i.hraReceived()) + " but no rent is declared. Rent of "
                            + Money.format(rentNeeded) + " a year or more exempts up to " + Money.format(fullExemption)
                            + (profile.metro() == null ? ". Set whether you live in a metro city for an exact figure." : "."),
                    fullExemption, true, InvoiceCategory.RENT,
                    List.of("Monthly rent receipts", "Rental agreement", "Landlord's PAN if rent is above ₹1,00,000 a year"),
                    profile.withIncome(withRent(i, rentNeeded))));
        }

        if (i.houseProperty().signum() >= 0 && !i.housePropertyLetOut()) {
            BigDecimal interest = limits.selfOccupiedInterest();
            items.add(opportunity(base, rules, "24b", rules.label("housePropertyInterest"), "Home-loan interest",
                    "If you repay a home loan on a house you live in, up to " + Money.format(interest) + " of interest a year is deductible.",
                    interest, true, InvoiceCategory.HOME_LOAN_INTEREST,
                    List.of("Lender's interest certificate for the year"),
                    profile.withIncome(withHouse(i, i.houseProperty().subtract(interest).max(interest.negate())))));
        }

        if (d.section80E().signum() == 0) {
            items.add(new Opportunity("80e", rules.label("educationLoan"), "Education-loan interest",
                    "Interest on a loan for your own, your spouse's or your children's higher education is fully deductible for up to 8 years. There is no upper limit.",
                    null, null, null, false, true, InvoiceCategory.EDUCATION_LOAN_INTEREST,
                    List.of("Lender's interest certificate"), List.of(Regime.OLD)));
        }

        advisor.recommend(profile, rules).stream()
                .filter(recommendation -> recommendation.id().equals("employer-nps"))
                .findFirst()
                .ifPresent(recommendation -> items.add(employerNps(base, rules, profile, recommendation)));

        items.add(mealVouchers(base, rules, profile, year));

        List<Opportunity> sorted = items.stream()
                .sorted(Comparator.comparing(Opportunity::bestTaxSaving, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(Opportunity::oldRegimeSaving, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        TaxProfile common = profile.withDeductions(d
                .withSection80C(d.section80C().add(room80c))
                .withSection80CCD1B(d.section80CCD1B().add(roomNps))
                .withSection80D(Money.max(d.section80D(), d.parentsCovered() ? rules.section80dLimit(d.selfSenior(), true, d.parentsSenior()) : selfLimit)));
        BigDecimal commonSaving = base.best.subtract(best(calculator.compare(common, rules)));

        return new OpportunityReport(year, base.best, now.recommendedRegime(), Money.max(Money.ZERO, commonSaving),
                sorted, benefits.find(year, null), notes(base, commonSaving));
    }

    private Opportunity opportunity(Baseline base, TaxRules rules, String id, String section, String title, String detail,
                                    BigDecimal unused, boolean ifApplicable, InvoiceCategory category,
                                    List<String> documents, TaxProfile changed) {
        TaxComparison after = calculator.compare(changed, rules);
        BigDecimal oldSaving = base.now.oldRegime().totalTaxLiability().subtract(after.oldRegime().totalTaxLiability());
        BigDecimal bestSaving = Money.max(Money.ZERO, base.best.subtract(best(after)));
        boolean flips = base.now.recommendedRegime() == Regime.NEW
                && after.oldRegime().totalTaxLiability().compareTo(after.newRegime().totalTaxLiability()) < 0;
        String verdict = bestSaving.signum() > 0
                ? " This lowers your tax by " + Money.format(bestSaving) + (flips ? " because the old regime becomes cheaper." : ".")
                : " Under the old regime it saves " + Money.format(oldSaving) + ", but the new regime stays cheaper for you, so it does not lower your tax on its own.";
        return new Opportunity(id, section, title, detail + verdict, unused, oldSaving, bestSaving, flips, ifApplicable,
                category, documents, List.of(Regime.OLD));
    }

    private Opportunity employerNps(Baseline base, TaxRules rules, TaxProfile profile, Recommendation recommendation) {
        Deductions d = profile.deductions();
        TaxProfile changed = profile.withDeductions(d.withSection80CCD2(d.section80CCD2().add(recommendation.headroom())));
        TaxComparison after = calculator.compare(changed, rules);
        BigDecimal bestSaving = Money.max(Money.ZERO, base.best.subtract(best(after)));
        return new Opportunity("employer-nps", rules.label("nps") + "(2)", "Employer NPS contribution",
                recommendation.detail(), recommendation.headroom(),
                base.now.oldRegime().totalTaxLiability().subtract(after.oldRegime().totalTaxLiability()),
                bestSaving, false, true, null, List.of("Nothing to upload. Ask HR to restructure your CTC."),
                List.of(Regime.OLD, Regime.NEW));
    }

    private Opportunity mealVouchers(Baseline base, TaxRules rules, TaxProfile profile, String year) {
        boolean newRules = !TaxYearDates.start(year).isBefore(MEAL_RULE_2026);
        int perMeal = newRules ? 200 : 50;
        BigDecimal yearly = Money.rupees((long) perMeal * MEALS_PER_YEAR);
        Income i = profile.income();
        BigDecimal moved = Money.min(yearly, i.salarySection17_1());
        TaxProfile changed = newRules
                ? profile.withIncome(withSalary(i, i.salarySection17_1().subtract(moved)))
                : profile.withIncome(withOtherExemptions(i, i.otherExemptions().add(moved)));
        TaxComparison after = calculator.compare(changed, rules);
        BigDecimal bestSaving = Money.max(Money.ZERO, base.best.subtract(best(after)));
        String detail = "Meals or meal vouchers from your employer are tax-free up to " + Money.format(Money.rupees(perMeal))
                + " per meal" + (newRules ? " under both regimes" : " under the old regime only")
                + ". Moving about " + Money.format(moved) + " of salary into meal vouchers (one meal on 22 working days a month) "
                + (bestSaving.signum() > 0
                        ? "lowers your tax by " + Money.format(bestSaving) + "."
                        : "does not lower your tax, because you are better off in the new regime where this exemption does not apply.")
                + " Your own restaurant or grocery bills give no benefit.";
        return new Opportunity("meal-vouchers", newRules ? "Rule 15 (2026)" : "Rule 3(7)(iii)", "Employer meal vouchers",
                detail, moved, base.now.oldRegime().totalTaxLiability().subtract(after.oldRegime().totalTaxLiability()),
                bestSaving, false, true, null, List.of("Nothing to upload. Ask HR whether meal vouchers are offered."),
                newRules ? List.of(Regime.OLD, Regime.NEW) : List.of(Regime.OLD));
    }

    private static List<String> notes(Baseline base, BigDecimal commonSaving) {
        List<String> notes = new ArrayList<>();
        if (base.now.recommendedRegime() == Regime.NEW && commonSaving.signum() <= 0) {
            notes.add("Even after using the usual deductions (Section 80C, extra NPS and health insurance), the new regime stays cheaper for you. Do not buy insurance or investments just for tax; only employer NPS and meal vouchers can still lower your tax.");
        }
        notes.add("Items marked ifApplicable depend on facts we do not know yet (rent, home loan, parents' policy). Upload the documents only if they apply to you.");
        notes.add("Estimates only. Confirm with a Chartered Accountant or the e-filing portal before filing.");
        return List.copyOf(notes);
    }

    private static BigDecimal best(TaxComparison comparison) {
        return comparison.oldRegime().totalTaxLiability().min(comparison.newRegime().totalTaxLiability());
    }

    private static Deductions withParents(Deductions d, BigDecimal section80D) {
        return new Deductions(d.section80C(), d.section80CCC(), d.section80CCD1(), d.section80CCD1B(), d.section80CCD2(),
                d.section80CCH(), section80D, d.section80E(), d.section80G(), d.section80TTA(), d.familyPension(), d.other(),
                d.selfSenior(), true, d.parentsSenior());
    }

    private static Income withRent(Income i, BigDecimal rent) {
        return new Income(i.salarySection17_1(), i.perquisites(), i.profitsInLieu(), i.salaryFromOtherEmployers(),
                i.basicPlusDa(), i.hraReceived(), rent, i.hraExemption(), i.ltaExemption(), i.otherExemptions(),
                i.professionalTax(), i.houseProperty(), i.housePropertyLetOut(), i.otherIncome());
    }

    private static Income withHouse(Income i, BigDecimal house) {
        return new Income(i.salarySection17_1(), i.perquisites(), i.profitsInLieu(), i.salaryFromOtherEmployers(),
                i.basicPlusDa(), i.hraReceived(), i.rentPaid(), i.hraExemption(), i.ltaExemption(), i.otherExemptions(),
                i.professionalTax(), house, i.housePropertyLetOut(), i.otherIncome());
    }

    private static Income withSalary(Income i, BigDecimal salary) {
        return new Income(salary, i.perquisites(), i.profitsInLieu(), i.salaryFromOtherEmployers(),
                i.basicPlusDa(), i.hraReceived(), i.rentPaid(), i.hraExemption(), i.ltaExemption(), i.otherExemptions(),
                i.professionalTax(), i.houseProperty(), i.housePropertyLetOut(), i.otherIncome());
    }

    private static Income withOtherExemptions(Income i, BigDecimal exemptions) {
        return new Income(i.salarySection17_1(), i.perquisites(), i.profitsInLieu(), i.salaryFromOtherEmployers(),
                i.basicPlusDa(), i.hraReceived(), i.rentPaid(), i.hraExemption(), i.ltaExemption(), exemptions,
                i.professionalTax(), i.houseProperty(), i.housePropertyLetOut(), i.otherIncome());
    }

    private record Baseline(TaxComparison now, BigDecimal best) {
        Baseline(TaxComparison now) {
            this(now, OpportunityService.best(now));
        }
    }

    public record Opportunity(String id, String section, String title, String detail, BigDecimal unusedLimit,
                              BigDecimal oldRegimeSaving, BigDecimal bestTaxSaving, boolean makesOldRegimeCheaper,
                              boolean ifApplicable, InvoiceCategory invoiceCategory, List<String> documentsToUpload,
                              List<Regime> regimes) {
    }

    public record OpportunityReport(String year, BigDecimal currentBestTax, Regime recommendedRegime,
                                    BigDecimal savingFromCommonDeductions, List<Opportunity> opportunities,
                                    List<BenefitCatalog.Benefit> otherBenefits, List<String> notes) {
    }
}
