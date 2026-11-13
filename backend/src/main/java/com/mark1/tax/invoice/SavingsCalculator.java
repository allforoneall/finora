package com.mark1.tax.invoice;

import com.mark1.tax.advisor.RecommendationEngine;
import com.mark1.tax.engine.AgeGroup;
import com.mark1.tax.engine.Deductions;
import com.mark1.tax.engine.Income;
import com.mark1.tax.engine.Money;
import com.mark1.tax.engine.Regime;
import com.mark1.tax.engine.ReturnFacts;
import com.mark1.tax.engine.TaxCalculator;
import com.mark1.tax.engine.TaxComparison;
import com.mark1.tax.engine.TaxProfile;
import com.mark1.tax.engine.TaxResult;
import com.mark1.tax.rules.TaxRules;
import com.mark1.tax.rules.TaxYearDates;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
public class SavingsCalculator {

    /** Loans sanctioned in these windows can claim interest beyond the 24(b) limit. */
    static final LocalDate FIRST_HOME_FROM = LocalDate.of(2016, 4, 1);
    static final LocalDate FIRST_HOME_UNTIL = LocalDate.of(2017, 3, 31);
    static final LocalDate AFFORDABLE_HOME_FROM = LocalDate.of(2019, 4, 1);
    static final LocalDate AFFORDABLE_HOME_UNTIL = LocalDate.of(2022, 3, 31);
    /** Under the 1961 Act, loans taken before this date are limited to the repair-loan amount. */
    static final LocalDate FULL_INTEREST_FROM = LocalDate.of(1999, 4, 1);

    private final TaxCalculator calculator;
    private final RecommendationEngine advisor;

    public SavingsCalculator(TaxCalculator calculator, RecommendationEngine advisor) {
        this.calculator = calculator;
        this.advisor = advisor;
    }

    public SavingsReport report(TaxProfile profile, List<Invoice> invoices, TaxRules rules) {
        List<Invoice> counted = new ArrayList<>();
        List<String> reasons = new ArrayList<>();
        for (Invoice invoice : invoices) {
            String reason = rejection(invoice, rules, profile, invoices);
            reasons.add(reason);
            if (reason == null) {
                counted.add(invoice);
            }
        }

        // Interest earned is income whether or not it is deductible, so it belongs in the starting point.
        TaxProfile base = withInterestIncome(profile, counted);
        Applied applied = apply(base, counted, rules);
        TaxProfile after = applied.profile();
        TaxComparison before = calculator.compare(base, rules);
        TaxComparison withInvoices = calculator.compare(after, rules);
        BigDecimal bestBefore = best(before);
        BigDecimal bestAfter = best(withInvoices);

        List<SavingsReport.InvoiceOutcome> outcomes = new ArrayList<>();
        for (int index = 0; index < invoices.size(); index++) {
            Invoice invoice = invoices.get(index);
            String reason = reasons.get(index);
            BillExplainer.Effect effect = null;
            if (reason == null) {
                List<Invoice> others = new ArrayList<>(counted);
                others.remove(invoice);
                TaxComparison without = calculator.compare(apply(base, others, rules).profile(), rules);
                effect = BillExplainer.Effect.between(without, withInvoices);
            }
            outcomes.add(BillExplainer.outcome(invoice, reason, effect, after, rules));
        }

        return new SavingsReport(
                rules.id(),
                before,
                withInvoices,
                bestBefore,
                bestAfter,
                bestBefore.subtract(bestAfter),
                withInvoices.recommendedRegime(),
                sections(base, applied, withInvoices, rules),
                List.copyOf(outcomes),
                advisor.recommend(after, rules),
                notes(base, applied, before, withInvoices, bestBefore.subtract(bestAfter), rules),
                after
        );
    }

    /** What a bill would do, for a year with no tax profile yet: section, regime and limits, without rupee figures. */
    public SavingsReport.InvoiceOutcome describe(Invoice invoice, TaxRules rules) {
        return BillExplainer.outcome(invoice, rejection(invoice, rules, null, List.of(invoice)), null, null, rules);
    }

    /** The profile with every counted bill added, plus the per-section totals the report shows. */
    private record Applied(TaxProfile profile, Income income, BigDecimal added80c, BigDecimal addedNps,
                           BigDecimal addedEducation, BigDecimal interest, BigDecimal rent,
                           BigDecimal healthPaid, BigDecimal new80d, boolean parentsCovered, boolean parentsSenior,
                           BigDecimal medicalPaid, BigDecimal evPaid, BigDecimal political,
                           BigDecimal donated, BigDecimal donationDeduction,
                           BigDecimal dependentCare, BigDecimal research, BigDecimal firstHome, BigDecimal affordableHome,
                           BigDecimal interestEarned, BigDecimal interestDeductible) {
    }

    private static TaxProfile withInterestIncome(TaxProfile profile, List<Invoice> counted) {
        BigDecimal earned = counted.stream().filter(invoice -> invoice.getCategory().interest())
                .map(invoice -> Money.roundRupee(invoice.getAmount())).reduce(Money.ZERO, BigDecimal::add);
        if (earned.signum() == 0) {
            return profile;
        }
        Income i = profile.income();
        return profile.withIncome(new Income(i.salarySection17_1(), i.perquisites(), i.profitsInLieu(),
                i.salaryFromOtherEmployers(), i.basicPlusDa(), i.hraReceived(), i.rentPaid(), i.hraExemption(),
                i.ltaExemption(), i.otherExemptions(), i.professionalTax(), i.houseProperty(), i.housePropertyLetOut(),
                i.otherIncome().add(earned)));
    }

    private Applied apply(TaxProfile base, List<Invoice> counted, TaxRules rules) {
        TaxRules.Limits limits = rules.limits();
        Map<InvoiceCategory, BigDecimal> totals = new EnumMap<>(InvoiceCategory.class);
        List<Invoice> donations = new ArrayList<>();
        for (Invoice invoice : counted) {
            totals.merge(invoice.getCategory(), Money.roundRupee(invoice.getAmount()), BigDecimal::add);
            if (invoice.getCategory() == InvoiceCategory.DONATION) {
                donations.add(invoice);
            }
        }

        Deductions d = base.deductions();
        Income i = base.income();
        boolean senior = base.ageGroup() != AgeGroup.BELOW_60;

        BigDecimal added80c = sum(totals, InvoiceCategory.LIFE_INSURANCE, InvoiceCategory.TUITION_FEES,
                InvoiceCategory.INVESTMENT_80C, InvoiceCategory.HOME_LOAN_PRINCIPAL);
        BigDecimal addedNps = sum(totals, InvoiceCategory.NPS);
        BigDecimal addedEducation = sum(totals, InvoiceCategory.EDUCATION_LOAN_INTEREST);
        BigDecimal rent = sum(totals, InvoiceCategory.RENT);

        BigDecimal selfPremium = sum(totals, InvoiceCategory.HEALTH_INSURANCE_SELF);
        BigDecimal parentsPremium = sum(totals, InvoiceCategory.HEALTH_INSURANCE_PARENTS);
        BigDecimal selfMedical = sum(totals, InvoiceCategory.SENIOR_MEDICAL_SELF);
        BigDecimal parentsMedical = sum(totals, InvoiceCategory.SENIOR_MEDICAL_PARENTS);
        BigDecimal checkupPaid = sum(totals, InvoiceCategory.PREVENTIVE_CHECKUP);
        BigDecimal checkup = Money.min(checkupPaid, limits.preventiveCheckup());
        boolean parentsSenior = d.parentsSenior() || parentsMedical.signum() > 0;
        BigDecimal selfLimit = d.selfSenior() ? limits.section80dSelfSenior() : limits.section80dSelf();
        BigDecimal parentsLimit = parentsSenior ? limits.section80dParentsSenior() : limits.section80dParents();
        BigDecimal selfPaid = d.section80D().add(selfPremium).add(selfMedical);
        BigDecimal selfCounted = Money.min(selfPaid.add(checkup), selfLimit);
        BigDecimal checkupOnSelf = Money.max(Money.ZERO, Money.min(checkup, selfLimit.subtract(selfPaid)));
        BigDecimal checkupLeft = checkup.subtract(checkupOnSelf);
        BigDecimal parentsPaid = parentsPremium.add(parentsMedical);
        BigDecimal parentsCounted = parentsPaid.signum() > 0
                ? Money.min(parentsPaid.add(checkupLeft), parentsLimit)
                : Money.ZERO;
        boolean parentsCovered = d.parentsCovered() || parentsPaid.signum() > 0;
        BigDecimal new80d = selfCounted.add(parentsCounted);

        BigDecimal medicalPaid = sum(totals, InvoiceCategory.MEDICAL_TREATMENT);
        BigDecimal medical = Money.min(medicalPaid,
                d.selfSenior() ? limits.specifiedDiseaseSenior() : limits.specifiedDisease());
        BigDecimal evPaid = sum(totals, InvoiceCategory.EV_LOAN_INTEREST);
        BigDecimal ev = Money.min(evPaid, limits.evLoanInterest());
        BigDecimal political = sum(totals, InvoiceCategory.POLITICAL_DONATION);
        BigDecimal research = sum(totals, InvoiceCategory.RESEARCH_DONATION);
        BigDecimal dependentCare = dependentCare(counted, limits);

        BigDecimal interestEarned = sum(totals, InvoiceCategory.SAVINGS_INTEREST, InvoiceCategory.DEPOSIT_INTEREST);
        BigDecimal interestDeductible = senior ? interestEarned : sum(totals, InvoiceCategory.SAVINGS_INTEREST);

        HomeLoan loan = homeLoan(base, counted, rules);

        Income afterIncome = new Income(i.salarySection17_1(), i.perquisites(), i.profitsInLieu(),
                i.salaryFromOtherEmployers(), i.basicPlusDa(), i.hraReceived(), i.rentPaid().add(rent),
                i.hraExemption(), i.ltaExemption(), i.otherExemptions(), i.professionalTax(), loan.houseProperty(),
                i.housePropertyLetOut(), i.otherIncome());
        BigDecimal other = d.other().add(medical).add(ev).add(political).add(research).add(dependentCare)
                .add(loan.firstHome()).add(loan.affordableHome());
        Deductions withoutDonations = new Deductions(d.section80C().add(added80c), d.section80CCC(), d.section80CCD1(),
                d.section80CCD1B().add(addedNps), d.section80CCD2(), d.section80CCH(), new80d, d.section80E().add(addedEducation),
                d.section80G(), d.section80TTA().add(interestDeductible), d.familyPension(), other,
                d.selfSenior(), parentsCovered, parentsSenior);
        TaxProfile intermediate = base.withIncome(afterIncome).withDeductions(withoutDonations);

        BigDecimal donationDeduction = donationDeduction(donations, intermediate, rules);
        Deductions afterDeductions = new Deductions(withoutDonations.section80C(), withoutDonations.section80CCC(),
                withoutDonations.section80CCD1(), withoutDonations.section80CCD1B(), withoutDonations.section80CCD2(),
                withoutDonations.section80CCH(), withoutDonations.section80D(), withoutDonations.section80E(),
                d.section80G().add(donationDeduction), withoutDonations.section80TTA(),
                withoutDonations.familyPension(), withoutDonations.other(), d.selfSenior(), parentsCovered,
                parentsSenior);

        return new Applied(intermediate.withDeductions(afterDeductions), afterIncome, added80c, addedNps, addedEducation,
                loan.interest(), rent, selfPremium.add(parentsPremium).add(selfMedical).add(parentsMedical).add(checkupPaid),
                new80d, parentsCovered, parentsSenior, medicalPaid, evPaid, political,
                sum(totals, InvoiceCategory.DONATION), donationDeduction, dependentCare, research,
                loan.firstHome(), loan.affordableHome(), interestEarned, interestDeductible);
    }

    /** Section 80DD is a flat amount however much was spent, so several bills still give it once. */
    private static BigDecimal dependentCare(List<Invoice> counted, TaxRules.Limits limits) {
        boolean any = false;
        boolean severe = false;
        for (Invoice invoice : counted) {
            if (invoice.getCategory() == InvoiceCategory.DISABLED_DEPENDENT) {
                any = true;
                severe |= invoice.isSevereDisability();
            }
        }
        if (!any) {
            return Money.ZERO;
        }
        return severe ? limits.severeDisability() : limits.disability();
    }

    /**
     * Home-loan interest: 24(b) up to the self-occupied limit (the repair-loan limit for repair loans and, under the
     * 1961 Act, loans before April 1999), then 80EE or 80EEA for interest left over on loans sanctioned in their windows.
     */
    record HomeLoan(BigDecimal interest, BigDecimal houseProperty, BigDecimal firstHome, BigDecimal affordableHome) {
    }

    static HomeLoan homeLoan(TaxProfile base, List<Invoice> counted, TaxRules rules) {
        TaxRules.Limits limits = rules.limits();
        Income i = base.income();
        BigDecimal repair = Money.ZERO;
        BigDecimal purchase = Money.ZERO;
        BigDecimal firstHomeInterest = Money.ZERO;
        BigDecimal affordableInterest = Money.ZERO;
        for (Invoice invoice : counted) {
            if (invoice.getCategory() != InvoiceCategory.HOME_LOAN_INTEREST) {
                continue;
            }
            BigDecimal amount = Money.roundRupee(invoice.getAmount());
            if (repairLimited(invoice, rules)) {
                repair = repair.add(amount);
                continue;
            }
            purchase = purchase.add(amount);
            LocalDate sanctioned = invoice.getLoanSanctionedOn();
            if (within(sanctioned, FIRST_HOME_FROM, FIRST_HOME_UNTIL)) {
                firstHomeInterest = firstHomeInterest.add(amount);
            } else if (within(sanctioned, AFFORDABLE_HOME_FROM, AFFORDABLE_HOME_UNTIL)) {
                affordableInterest = affordableInterest.add(amount);
            }
        }
        BigDecimal total = repair.add(purchase);
        if (total.signum() == 0) {
            return new HomeLoan(Money.ZERO, i.houseProperty(), Money.ZERO, Money.ZERO);
        }
        if (i.housePropertyLetOut()) {
            return new HomeLoan(total, i.houseProperty().subtract(total), Money.ZERO, Money.ZERO);
        }
        BigDecimal fromForm = Money.max(Money.ZERO, i.houseProperty().negate());
        BigDecimal claimed = fromForm.add(Money.min(repair, limits.repairLoanInterest())).add(purchase);
        BigDecimal house = i.houseProperty().subtract(claimed.subtract(fromForm)).max(limits.selfOccupiedInterest().negate());
        BigDecimal leftOver = Money.min(purchase, Money.max(Money.ZERO, claimed.subtract(limits.selfOccupiedInterest())));
        BigDecimal firstHome = Money.min(Money.min(leftOver, firstHomeInterest), limits.firstHomeLoanInterest());
        BigDecimal affordable = Money.min(Money.min(leftOver.subtract(firstHome), affordableInterest),
                limits.affordableHomeLoanInterest());
        return new HomeLoan(total, house, firstHome, affordable);
    }

    static boolean repairLimited(Invoice invoice, TaxRules rules) {
        LocalDate sanctioned = invoice.getLoanSanctionedOn();
        return invoice.isRepairLoan()
                || (rules.act1961() && sanctioned != null && sanctioned.isBefore(FULL_INTEREST_FROM));
    }

    static boolean within(LocalDate date, LocalDate from, LocalDate until) {
        return date != null && !date.isBefore(from) && !date.isAfter(until);
    }

    private static List<SavingsReport.SectionSummary> sections(TaxProfile base, Applied a, TaxComparison withInvoices,
                                                               TaxRules rules) {
        TaxRules.Limits limits = rules.limits();
        Deductions d = base.deductions();
        Income i = base.income();
        List<SavingsReport.SectionSummary> sections = new ArrayList<>();
        BigDecimal form80c = d.section80C().add(d.section80CCC()).add(d.section80CCD1());
        sections.add(capped("80c", rules.label("investments"), "Investments and payments", form80c, a.added80c(), limits.section80cCombined()));
        sections.add(capped("80ccd1b", rules.label("nps") + " (additional)", "Additional NPS", d.section80CCD1B(), a.addedNps(), limits.section80ccd1b()));
        BigDecimal limit80d = rules.section80dLimit(d.selfSenior(), a.parentsCovered(), a.parentsSenior());
        sections.add(new SavingsReport.SectionSummary("80d", rules.label("healthInsurance"), "Health insurance and senior medical bills",
                d.section80D(), a.healthPaid(), limit80d,
                Money.min(a.new80d(), limit80d), Money.max(Money.ZERO, limit80d.subtract(a.new80d()))));
        if (d.section80E().add(a.addedEducation()).signum() > 0) {
            sections.add(new SavingsReport.SectionSummary("80e", rules.label("educationLoan"), "Education-loan interest",
                    d.section80E(), a.addedEducation(), null, d.section80E().add(a.addedEducation()), null));
        }
        BigDecimal formInterest = Money.max(Money.ZERO, i.houseProperty().negate());
        if (formInterest.add(a.interest()).signum() > 0) {
            sections.add(capped("24b", rules.label("housePropertyInterest"), "Home-loan interest", formInterest, a.interest(), limits.selfOccupiedInterest()));
        }
        if (a.firstHome().signum() > 0) {
            sections.add(new SavingsReport.SectionSummary("80ee", rules.label("firstHomeLoan"), "Home-loan interest above the 24(b) limit",
                    Money.ZERO, a.firstHome(), limits.firstHomeLoanInterest(), a.firstHome(), limits.firstHomeLoanInterest().subtract(a.firstHome())));
        }
        if (a.affordableHome().signum() > 0) {
            sections.add(new SavingsReport.SectionSummary("80eea", rules.label("affordableHomeLoan"), "Home-loan interest above the 24(b) limit",
                    Money.ZERO, a.affordableHome(), limits.affordableHomeLoanInterest(), a.affordableHome(),
                    limits.affordableHomeLoanInterest().subtract(a.affordableHome())));
        }
        boolean hra = TaxCalculator.hasHra(i);
        if (hra && (a.rent().signum() > 0 || i.hraExemption().signum() > 0)) {
            BigDecimal counted = a.rent().signum() > 0 && i.hraReceived().signum() > 0 && i.basicPlusDa().signum() > 0
                    ? TaxCalculator.hraExemption(a.income(), Boolean.TRUE.equals(base.metro()))
                    : i.hraExemption();
            sections.add(new SavingsReport.SectionSummary("hra", rules.label("hra"), "Rent (HRA exemption)",
                    i.hraExemption(), a.rent(), null, counted, null));
        } else if (!hra && a.rent().signum() > 0) {
            BigDecimal cap = limits.rentWithoutHraMonthly().multiply(BigDecimal.valueOf(12));
            BigDecimal counted = withInvoices.oldRegime().rentWithoutHra();
            sections.add(new SavingsReport.SectionSummary("80gg", rules.label("rentWithoutHra"), "Rent (no HRA in salary)",
                    Money.ZERO, a.rent(), cap, counted, Money.max(Money.ZERO, cap.subtract(counted))));
        }
        if (a.medicalPaid().signum() > 0) {
            sections.add(capped("80ddb", rules.label("specifiedDisease"), "Treatment of specified diseases", Money.ZERO,
                    a.medicalPaid(), d.selfSenior() ? limits.specifiedDiseaseSenior() : limits.specifiedDisease()));
        }
        if (a.dependentCare().signum() > 0) {
            sections.add(new SavingsReport.SectionSummary("80dd", rules.label("disabledDependent"), "Care of a dependant with a disability",
                    Money.ZERO, a.dependentCare(), a.dependentCare(), a.dependentCare(), Money.ZERO));
        }
        if (a.evPaid().signum() > 0) {
            sections.add(capped("80eeb", rules.label("evLoan"), "Electric-vehicle loan interest", Money.ZERO,
                    a.evPaid(), limits.evLoanInterest()));
        }
        if (d.section80G().add(a.donated()).signum() > 0) {
            sections.add(new SavingsReport.SectionSummary("80g", rules.label("donations"), "Donations",
                    d.section80G(), a.donated(), null, d.section80G().add(a.donationDeduction()), null));
        }
        if (a.research().signum() > 0) {
            sections.add(new SavingsReport.SectionSummary("80gga", rules.label("researchDonation"), "Donations for research or rural development",
                    Money.ZERO, a.research(), null, a.research(), null));
        }
        if (a.political().signum() > 0) {
            sections.add(new SavingsReport.SectionSummary("80ggc", rules.label("politicalDonation"), "Political contributions",
                    Money.ZERO, a.political(), null, a.political(), null));
        }
        if (a.interestEarned().signum() > 0) {
            boolean senior = base.ageGroup() != AgeGroup.BELOW_60;
            BigDecimal limit = senior ? limits.section80ttb() : limits.section80tta();
            BigDecimal counted = Money.min(d.section80TTA().add(a.interestDeductible()), limit);
            sections.add(new SavingsReport.SectionSummary("80tta", rules.label(senior ? "depositInterestSenior" : "depositInterest"),
                    senior ? "Interest on deposits" : "Savings-account interest", d.section80TTA(), a.interestEarned(), limit,
                    counted, Money.max(Money.ZERO, limit.subtract(counted))));
        }
        return List.copyOf(sections);
    }

    /**
     * @param profile the year's profile, or null when there is none
     * @param all     every bill for the year, to spot clashes such as medical bills alongside an insurance premium
     */
    private static String rejection(Invoice invoice, TaxRules rules, TaxProfile profile, List<Invoice> all) {
        InvoiceCategory category = invoice.getCategory();
        if (!category.deductible()) {
            return switch (category) {
                case UTILITY -> "Electricity, water and gas bills don't reduce income tax.";
                case PHONE_INTERNET -> "A phone or internet bill you pay yourself isn't deductible.";
                default -> "Not a deduction for individuals. GST paid on personal purchases cannot be claimed back.";
            };
        }
        if (invoice.isDeclaredToEmployer()) {
            return "Marked as already declared to the employer, so it is inside the Form 16 figures.";
        }
        if (invoice.getInvoiceDate() != null && !TaxYearDates.contains(rules.id(), invoice.getInvoiceDate())) {
            return "Dated outside " + rules.displayName() + ".";
        }
        boolean cash = invoice.getPaymentMode() == PaymentMode.CASH;
        boolean seniorMedical = category == InvoiceCategory.SENIOR_MEDICAL_SELF || category == InvoiceCategory.SENIOR_MEDICAL_PARENTS;
        if (cash && (category == InvoiceCategory.HEALTH_INSURANCE_SELF || category == InvoiceCategory.HEALTH_INSURANCE_PARENTS)) {
            return "Health insurance paid in cash does not qualify. Only the preventive check-up can be paid in cash.";
        }
        if (cash && seniorMedical) {
            return "Medical bills paid in cash don't count under section " + rules.label("healthInsurance") + ". Only the preventive check-up can be paid in cash.";
        }
        if (cash && (category == InvoiceCategory.DONATION || category == InvoiceCategory.RESEARCH_DONATION)
                && invoice.getAmount().compareTo(rules.limits().donationCashLimit()) > 0) {
            return "Cash donations above " + Money.format(rules.limits().donationCashLimit()) + " do not qualify.";
        }
        if (cash && category == InvoiceCategory.POLITICAL_DONATION) {
            return "Contributions to a political party paid in cash do not qualify.";
        }
        if (category == InvoiceCategory.SENIOR_MEDICAL_SELF) {
            if (profile != null && profile.ageGroup() == AgeGroup.BELOW_60) {
                return "Medical bills count under section " + rules.label("healthInsurance")
                        + " only when the patient is 60 or older. Below 60, only health-insurance premiums and check-ups count.";
            }
            if (has(all, InvoiceCategory.HEALTH_INSURANCE_SELF) || (profile != null && profile.deductions().section80D().signum() > 0)) {
                return "You pay a health-insurance premium for yourself or your family, so medical bills don't count; the premium uses the "
                        + rules.label("healthInsurance") + " limit instead.";
            }
        }
        if (category == InvoiceCategory.SENIOR_MEDICAL_PARENTS
                && (has(all, InvoiceCategory.HEALTH_INSURANCE_PARENTS) || (profile != null && profile.deductions().parentsCovered()))) {
            return "Your parents have health insurance, so their medical bills don't count; the premium uses the "
                    + rules.label("healthInsurance") + " limit instead.";
        }
        if (category == InvoiceCategory.RESEARCH_DONATION && profile != null
                && profile.returnFacts().business() != ReturnFacts.BusinessIncome.NONE) {
            return "Section " + rules.label("researchDonation") + " isn't allowed when your income includes business or profession income.";
        }
        return null;
    }

    private static boolean has(List<Invoice> invoices, InvoiceCategory category) {
        return invoices.stream().anyMatch(invoice -> invoice.getCategory() == category && !invoice.isDeclaredToEmployer());
    }

    private BigDecimal donationDeduction(List<Invoice> donations, TaxProfile profile, TaxRules rules) {
        if (donations.isEmpty()) {
            return Money.ZERO;
        }
        BigDecimal uncapped = BigDecimal.ZERO;
        BigDecimal capped100 = BigDecimal.ZERO;
        BigDecimal capped50 = BigDecimal.ZERO;
        for (Invoice donation : donations) {
            int percent = donation.getDonationPercent() == null ? 50 : donation.getDonationPercent();
            BigDecimal amount = Money.roundRupee(donation.getAmount());
            if (!donation.isDonationCapped()) {
                uncapped = uncapped.add(Money.percent(amount, percent));
            } else if (percent == 100) {
                capped100 = capped100.add(amount);
            } else {
                capped50 = capped50.add(amount);
            }
        }
        BigDecimal cappedDeduction = BigDecimal.ZERO;
        if (capped100.add(capped50).signum() > 0) {
            TaxResult old = calculator.calculate(profile, rules, Regime.OLD);
            BigDecimal otherDeductions = old.chapterViaDeductions().subtract(profile.deductions().section80G());
            BigDecimal adjusted = Money.max(Money.ZERO, old.grossTotalIncome().subtract(otherDeductions));
            BigDecimal room = Money.percent(adjusted, rules.limits().donationQualifyingPercent());
            BigDecimal full = capped100.min(room);
            BigDecimal half = capped50.min(room.subtract(full).max(BigDecimal.ZERO));
            cappedDeduction = full.add(Money.percent(half, 50));
        }
        return uncapped.add(cappedDeduction).setScale(0, RoundingMode.HALF_UP);
    }

    private static List<String> notes(TaxProfile base, Applied applied, TaxComparison before, TaxComparison after,
                                      BigDecimal saving, TaxRules rules) {
        List<String> notes = new ArrayList<>();
        BigDecimal rent = applied.rent();
        if (after.recommendedRegime() == Regime.NEW && saving.signum() == 0) {
            notes.add("The new regime is still cheaper for you, and these purchases do not reduce tax under it. Keep the receipts in case you pick the old regime later.");
        }
        if (before.recommendedRegime() == Regime.NEW && after.recommendedRegime() == Regime.OLD) {
            notes.add("With these invoices the old regime becomes cheaper. You would need to choose the old regime when filing.");
        }
        boolean hra = TaxCalculator.hasHra(base.income());
        if (rent.signum() > 0 && !hra) {
            notes.add("Your salary shows no HRA, so rent is claimed under section " + rules.label("rentWithoutHra")
                    + " (old regime only). It needs Form 10BA, and you can't claim it if you, your spouse or a minor child own a house where you live or work.");
        }
        if (rent.signum() > 0 && hra && base.income().basicPlusDa().signum() == 0) {
            notes.add("Basic pay is needed to work out the HRA exemption. Add it to your profile.");
        }
        if (rent.signum() > 0 && hra && base.metro() == null) {
            notes.add("Your city is not set, so the HRA exemption uses the 40% limit. It is 50% in " + rules.metroCityList() + ".");
        }
        if (applied.interestEarned().signum() > 0) {
            notes.add("Interest of " + Money.format(applied.interestEarned())
                    + " from your interest bills is counted as income in both regimes; report it under Income from other sources.");
        }
        if (applied.dependentCare().signum() > 0) {
            notes.add("Section " + rules.label("disabledDependent") + " needs the dependant's disability certificate, and Form 10-IA for autism, cerebral palsy or multiple disabilities."
                    + " It can't be claimed if the dependant claims section " + rules.label("disability") + " for themselves.");
        }
        notes.add("Estimates only. Confirm with a Chartered Accountant or the e-filing portal before filing.");
        return List.copyOf(notes);
    }

    private static SavingsReport.SectionSummary capped(String key, String section, String title,
                                                       BigDecimal fromForm, BigDecimal fromInvoices, BigDecimal limit) {
        BigDecimal total = fromForm.add(fromInvoices);
        BigDecimal counted = Money.min(total, limit);
        return new SavingsReport.SectionSummary(key, section, title, fromForm, fromInvoices, limit, counted,
                Money.max(Money.ZERO, limit.subtract(total)));
    }

    private static BigDecimal best(TaxComparison comparison) {
        return comparison.oldRegime().totalTaxLiability().min(comparison.newRegime().totalTaxLiability());
    }

    private static BigDecimal sum(Map<InvoiceCategory, BigDecimal> totals, InvoiceCategory... categories) {
        BigDecimal total = Money.ZERO;
        for (InvoiceCategory category : categories) {
            total = total.add(totals.getOrDefault(category, Money.ZERO));
        }
        return total;
    }
}
