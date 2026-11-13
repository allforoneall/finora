package com.mark1.tax.invoice;

import com.mark1.tax.advisor.RecommendationEngine;
import com.mark1.tax.engine.AgeGroup;
import com.mark1.tax.engine.Deductions;
import com.mark1.tax.engine.Income;
import com.mark1.tax.engine.Money;
import com.mark1.tax.engine.Regime;
import com.mark1.tax.engine.ReturnFacts;
import com.mark1.tax.engine.TaxCalculator;
import com.mark1.tax.engine.TaxProfile;
import com.mark1.tax.rules.TaxRules;
import com.mark1.tax.rules.TaxRulesCatalog;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SavingsCalculatorTest {

    private final TaxRules fy2024 = new TaxRulesCatalog().require("fy2024-25");
    private final TaxCalculator calculator = new TaxCalculator();
    private final SavingsCalculator savings = new SavingsCalculator(calculator, new RecommendationEngine(calculator));

    @Test
    void countsQualifyingInvoicesButKeepsTheCheaperNewRegime() {
        List<Invoice> invoices = new ArrayList<>(List.of(
                invoice(InvoiceCategory.LIFE_INSURANCE, 100000),
                invoice(InvoiceCategory.HEALTH_INSURANCE_SELF, 30000),
                invoice(InvoiceCategory.NPS, 50000),
                donation(10000, 100, false),
                invoice(InvoiceCategory.OTHER, 10000),
                cash(InvoiceCategory.HEALTH_INSURANCE_PARENTS, 20000)
        ));

        SavingsReport report = savings.report(salary(1200000), invoices, fy2024);

        assertThat(report.withoutInvoices().oldRegime().totalTaxLiability()).isEqualByComparingTo("163800");
        assertThat(report.withInvoices().oldRegime().taxableIncome()).isEqualByComparingTo("965000");
        assertThat(report.withInvoices().oldRegime().totalTaxLiability()).isEqualByComparingTo("109720");
        assertThat(report.withInvoices().newRegime().totalTaxLiability()).isEqualByComparingTo("71500");
        assertThat(report.recommendedRegime()).isEqualTo(Regime.NEW);
        assertThat(report.totalSaving()).isEqualByComparingTo("0");
        assertThat(report.notes()).anyMatch(note -> note.contains("new regime is still cheaper"));

        assertThat(section(report, "80d").counted()).isEqualByComparingTo("25000");
        assertThat(section(report, "80c").headroom()).isEqualByComparingTo("50000");
        assertThat(report.invoices()).filteredOn(outcome -> !outcome.counted()).hasSize(2);
        assertThat(report.invoices()).anyMatch(outcome -> outcome.reason().contains("GST paid on personal purchases"));
        assertThat(report.invoices()).anyMatch(outcome -> outcome.reason().contains("paid in cash"));
    }

    @Test
    void homeLoanInterestMakesTheOldRegimeCheaper() {
        List<Invoice> invoices = List.of(
                invoice(InvoiceCategory.LIFE_INSURANCE, 100000),
                invoice(InvoiceCategory.HEALTH_INSURANCE_SELF, 30000),
                invoice(InvoiceCategory.NPS, 50000),
                donation(10000, 100, false),
                invoice(InvoiceCategory.HOME_LOAN_INTEREST, 250000)
        );

        SavingsReport report = savings.report(salary(1200000), invoices, fy2024);

        assertThat(report.withInvoices().oldRegime().taxableIncome()).isEqualByComparingTo("765000");
        assertThat(report.withInvoices().oldRegime().totalTaxLiability()).isEqualByComparingTo("68120");
        assertThat(report.recommendedRegime()).isEqualTo(Regime.OLD);
        assertThat(report.totalSaving()).isEqualByComparingTo("3380");
        assertThat(section(report, "24b").counted()).isEqualByComparingTo("200000");
        assertThat(report.notes()).anyMatch(note -> note.contains("old regime becomes cheaper"));
    }

    @Test
    void cappedDonationIsLimitedToTenPercentOfAdjustedIncome() {
        SavingsReport report = savings.report(salary(600000), List.of(donation(100000, 100, true)), fy2024);

        assertThat(section(report, "80g").counted()).isEqualByComparingTo("55000");
    }

    @Test
    void preventiveCheckupSharesTheSelfLimit() {
        SavingsReport report = savings.report(salary(1200000), List.of(
                invoice(InvoiceCategory.HEALTH_INSURANCE_SELF, 24000),
                cash(InvoiceCategory.PREVENTIVE_CHECKUP, 3000)
        ), fy2024);

        assertThat(section(report, "80d").counted()).isEqualByComparingTo("25000");
    }

    @Test
    void ignoresInvoicesOutsideTheYearAndAlreadyDeclaredOnes() {
        InvoiceRequest outside = new InvoiceRequest(InvoiceCategory.LIFE_INSURANCE, "Insurer", null, "A1",
                LocalDate.of(2023, 12, 1), Money.rupees(50000), null, PaymentMode.DIGITAL, false, null, null, null, null, null);
        InvoiceRequest declared = new InvoiceRequest(InvoiceCategory.LIFE_INSURANCE, "Insurer", null, "A2",
                LocalDate.of(2024, 12, 1), Money.rupees(50000), null, PaymentMode.DIGITAL, true, null, null, null, null, null);

        SavingsReport report = savings.report(salary(1200000),
                List.of(new Invoice(1L, "fy2024-25", outside), new Invoice(1L, "fy2024-25", declared)), fy2024);

        assertThat(section(report, "80c").fromInvoices()).isEqualByComparingTo("0");
        assertThat(report.invoices()).allMatch(outcome -> !outcome.counted());
    }

    @Test
    void rentInAMetroUsesTheFiftyPercentLimit() {
        List<Invoice> rent = List.of(invoice(InvoiceCategory.RENT, 360000));

        SavingsReport metro = savings.report(salaried(1200000, 500000, 240000, true), rent, fy2024);
        SavingsReport elsewhere = savings.report(salaried(1200000, 500000, 240000, false), rent, fy2024);

        assertThat(section(metro, "hra").counted()).isEqualByComparingTo("240000");
        assertThat(section(elsewhere, "hra").counted()).isEqualByComparingTo("200000");
        SavingsReport.InvoiceOutcome bill = metro.invoices().get(0);
        assertThat(bill.section()).isEqualTo("10(13A)");
        assertThat(bill.regimes()).containsExactly(Regime.OLD);
        assertThat(bill.deduction()).isEqualByComparingTo("240000");
        assertThat(bill.details()).anyMatch(line -> line.contains("50% of basic pay, ₹2,50,000") && line.contains("₹2,40,000 of your HRA tax-free"));
        assertThat(bill.details()).anyMatch(line -> line.contains("landlord's PAN"));
        assertThat(elsewhere.invoices().get(0).details()).anyMatch(line -> line.contains("outside Delhi, Mumbai, Kolkata or Chennai"));
    }

    @Test
    void rentWithoutHraIsClaimedUnderSection80gg() {
        SavingsReport report = savings.report(salaried(1000000, 500000, 0, false),
                List.of(invoice(InvoiceCategory.RENT, 240000)), fy2024);

        assertThat(report.withInvoices().oldRegime().rentWithoutHra()).isEqualByComparingTo("60000");
        assertThat(report.withInvoices().newRegime().rentWithoutHra()).isEqualByComparingTo("0");
        assertThat(section(report, "80gg").counted()).isEqualByComparingTo("60000");
        SavingsReport.InvoiceOutcome bill = report.invoices().get(0);
        assertThat(bill.section()).isEqualTo("80GG");
        assertThat(bill.deduction()).isEqualByComparingTo("60000");
        assertThat(bill.details()).anyMatch(line -> line.contains("section 80GG"));
        assertThat(bill.details()).anyMatch(line -> line.contains("Form 10BA"));
        assertThat(report.withInvoices().oldRegime().notes()).anyMatch(note -> note.contains("80GG"));
    }

    @Test
    void eachBillShowsWhatItAddsOnceTheSharedLimitFillsUp() {
        SavingsReport report = savings.report(salary(1500000), List.of(
                invoice(InvoiceCategory.LIFE_INSURANCE, 100000),
                invoice(InvoiceCategory.INVESTMENT_80C, 80000)
        ), fy2024);

        SavingsReport.InvoiceOutcome first = report.invoices().get(0);
        SavingsReport.InvoiceOutcome second = report.invoices().get(1);
        assertThat(first.section()).isEqualTo("80C");
        assertThat(first.deduction()).isEqualByComparingTo("70000");
        assertThat(second.deduction()).isEqualByComparingTo("50000");
        assertThat(first.oldRegimeSaving()).isEqualByComparingTo("21840");
        assertThat(first.newRegimeSaving()).isEqualByComparingTo("0");
        assertThat(first.taxSaving()).isEqualByComparingTo("0");
        assertThat(first.headline()).isEqualTo("Saves ₹21,840 in the old regime");
        assertThat(first.details()).anyMatch(line -> line.contains("new regime is still cheaper"));
    }

    @Test
    void utilityAndPhoneBillsCarryNoBenefit() {
        SavingsReport report = savings.report(salary(1200000), List.of(
                invoice(InvoiceCategory.UTILITY, 3000),
                invoice(InvoiceCategory.PHONE_INTERNET, 1200)
        ), fy2024);

        assertThat(report.invoices()).allMatch(outcome -> !outcome.counted() && outcome.regimes().isEmpty()
                && outcome.headline().equals("No income-tax benefit"));
        assertThat(report.invoices().get(1).details()).anyMatch(line -> line.contains("reimburses"));
    }

    @Test
    void newDeductionsCountInTheOldRegimeWithinTheirLimits() {
        SavingsReport report = savings.report(salary(1500000), List.of(
                invoice(InvoiceCategory.MEDICAL_TREATMENT, 60000),
                invoice(InvoiceCategory.EV_LOAN_INTEREST, 90000),
                invoice(InvoiceCategory.POLITICAL_DONATION, 25000),
                cash(InvoiceCategory.POLITICAL_DONATION, 5000)
        ), fy2024);

        assertThat(section(report, "80ddb").counted()).isEqualByComparingTo("40000");
        assertThat(section(report, "80eeb").counted()).isEqualByComparingTo("90000");
        assertThat(section(report, "80ggc").counted()).isEqualByComparingTo("25000");
        assertThat(report.withInvoices().oldRegime().chapterViaDeductions()).isEqualByComparingTo("155000");
        assertThat(report.invoices().get(3).counted()).isFalse();
    }

    @Test
    void theNewActRulesUseEightMetroCitiesAndNewSectionNumbers() {
        TaxRules ty2026 = new TaxRulesCatalog().require("ty2026-27");

        assertThat(ty2026.hraMetroCities()).contains("Bengaluru", "Hyderabad", "Pune", "Ahmedabad").hasSize(8);
        assertThat(ty2026.label("rentWithoutHra")).isEqualTo("134");
        assertThat(fy2024.metroCityList()).isEqualTo("Delhi, Mumbai, Kolkata or Chennai");
    }

    @Test
    void repairLoanInterestIsCappedAtThirtyThousand() {
        SavingsReport report = savings.report(salary(1500000), List.of(loan(50000, LocalDate.of(2015, 5, 1), true)), fy2024);

        assertThat(report.withInvoices().oldRegime().houseProperty()).isEqualByComparingTo("-30000");
        assertThat(report.invoices().get(0).details()).anyMatch(line -> line.contains("repairs or renovation"));
    }

    @Test
    void interestAboveTwentyFourBGoesTo80eeaForLoansSanctionedFrom2019To2022() {
        SavingsReport report = savings.report(salary(1500000), List.of(loan(260000, LocalDate.of(2020, 6, 1), false)), fy2024);

        assertThat(report.withInvoices().oldRegime().houseProperty()).isEqualByComparingTo("-200000");
        assertThat(section(report, "80eea").counted()).isEqualByComparingTo("60000");
        assertThat(report.invoices().get(0).section()).isEqualTo("24(b) + 80EEA");
    }

    @Test
    void loansBefore1999AreLimitedUnderThe1961ActOnly() {
        Invoice old = loan(80000, LocalDate.of(1998, 1, 1), false);

        assertThat(SavingsCalculator.repairLimited(old, fy2024)).isTrue();
        assertThat(SavingsCalculator.repairLimited(old, new TaxRulesCatalog().require("ty2026-27"))).isFalse();
    }

    @Test
    void seniorMedicalBillsCountUnder80dOnlyWithoutInsurance() {
        TaxProfile senior = new TaxProfile("fy2024-25", AgeGroup.SENIOR, true, true, Regime.OLD,
                new Income(Money.rupees(1200000), null, null, null, null, null, null, null, null, null, null, null, false, null),
                new Deductions(null, null, null, null, null, null, null, null, null, null, null, null, true, false, false), null, null);

        SavingsReport alone = savings.report(senior, List.of(invoice(InvoiceCategory.SENIOR_MEDICAL_SELF, 60000)), fy2024);
        assertThat(section(alone, "80d").counted()).isEqualByComparingTo("50000");

        SavingsReport insured = savings.report(senior, List.of(invoice(InvoiceCategory.SENIOR_MEDICAL_SELF, 60000),
                invoice(InvoiceCategory.HEALTH_INSURANCE_SELF, 20000)), fy2024);
        assertThat(insured.invoices().get(0).counted()).isFalse();
        assertThat(insured.invoices().get(0).reason()).contains("health-insurance premium");

        SavingsReport young = savings.report(salary(1200000), List.of(invoice(InvoiceCategory.SENIOR_MEDICAL_SELF, 60000)), fy2024);
        assertThat(young.invoices().get(0).reason()).contains("60 or older");

        SavingsReport parents = savings.report(salary(1200000), List.of(invoice(InvoiceCategory.SENIOR_MEDICAL_PARENTS, 70000)), fy2024);
        assertThat(section(parents, "80d").counted()).isEqualByComparingTo("50000");
    }

    @Test
    void dependantWithDisabilityGivesOneFlatDeduction() {
        Invoice therapy = invoice(InvoiceCategory.DISABLED_DEPENDENT, 20000);
        Invoice severe = new Invoice(1L, "fy2024-25", new InvoiceRequest(InvoiceCategory.DISABLED_DEPENDENT, "Clinic", null, "D2",
                LocalDate.of(2024, 9, 1), Money.rupees(5000), null, PaymentMode.DIGITAL, false, null, null, null, null, null,
                null, null, true));

        SavingsReport report = savings.report(salary(1200000), List.of(therapy, severe), fy2024);

        assertThat(section(report, "80dd").counted()).isEqualByComparingTo("125000");
    }

    @Test
    void researchDonationsCountInFullButNotInCashOrWithBusinessIncome() {
        SavingsReport report = savings.report(salary(1200000),
                List.of(invoice(InvoiceCategory.RESEARCH_DONATION, 20000), cash(InvoiceCategory.RESEARCH_DONATION, 5000)), fy2024);
        assertThat(section(report, "80gga").counted()).isEqualByComparingTo("20000");
        assertThat(report.invoices().get(1).counted()).isFalse();

        TaxProfile business = salary(1200000).withReturnFacts(new ReturnFacts(null, null, null, null, null, null,
                ReturnFacts.BusinessIncome.PRESUMPTIVE, null, null, null, null, null));
        SavingsReport refused = savings.report(business, List.of(invoice(InvoiceCategory.RESEARCH_DONATION, 20000)), fy2024);
        assertThat(refused.invoices().get(0).reason()).contains("business");
    }

    @Test
    void interestIsIncomeAndOnlyTheDeductionCountsAsASaving() {
        SavingsReport report = savings.report(salary(1200000), List.of(invoice(InvoiceCategory.SAVINGS_INTEREST, 15000),
                invoice(InvoiceCategory.DEPOSIT_INTEREST, 40000)), fy2024);

        assertThat(report.withoutInvoices().oldRegime().otherIncome()).isEqualByComparingTo("55000");
        assertThat(section(report, "80tta").counted()).isEqualByComparingTo("10000");
        assertThat(report.invoices().get(0).section()).isEqualTo("80TTA");
        assertThat(report.invoices().get(0).deduction()).isEqualByComparingTo("10000");
        assertThat(report.invoices().get(1).headline()).isEqualTo("Taxable interest · no deduction below 60");
        assertThat(report.invoices().get(1).regimes()).isEmpty();
    }

    @Test
    void taxYear2026UsesTheNewActNumbers() {
        TaxRules ty2026 = new TaxRulesCatalog().require("ty2026-27");

        assertThat(ty2026.label("disabledDependent")).isEqualTo("127");
        assertThat(ty2026.label("disability")).isEqualTo("154");
        assertThat(ty2026.label("affordableHomeLoan")).isEqualTo("131");
        assertThat(ty2026.label("researchDonation")).isEqualTo("135");
        assertThat(ty2026.label("depositInterest")).isEqualTo("153");
        assertThat(ty2026.label("arrearsRelief")).isEqualTo("157");
    }

    private static Invoice loan(long interest, LocalDate sanctioned, boolean repair) {
        return new Invoice(1L, "fy2024-25", new InvoiceRequest(InvoiceCategory.HOME_LOAN_INTEREST, "Bank", null, "L1",
                LocalDate.of(2025, 3, 31), Money.rupees(interest), null, PaymentMode.DIGITAL, false, null, null, null, null, null,
                sanctioned, repair, null));
    }

    private static SavingsReport.SectionSummary section(SavingsReport report, String key) {
        return report.sections().stream().filter(section -> section.key().equals(key)).findFirst().orElseThrow();
    }

    private static TaxProfile salary(long gross) {
        return new TaxProfile("fy2024-25", AgeGroup.BELOW_60, true, true, Regime.NEW,
                new Income(Money.rupees(gross), null, null, null, null, null, null, null, null, null, null, null, false, null),
                Deductions.none(), null, null);
    }

    private static Invoice invoice(InvoiceCategory category, long amount) {
        return new Invoice(1L, "fy2024-25", request(category, amount, PaymentMode.DIGITAL, null, null));
    }

    private static Invoice cash(InvoiceCategory category, long amount) {
        return new Invoice(1L, "fy2024-25", request(category, amount, PaymentMode.CASH, null, null));
    }

    private static Invoice donation(long amount, int percent, boolean capped) {
        return new Invoice(1L, "fy2024-25", request(InvoiceCategory.DONATION, amount, PaymentMode.DIGITAL, percent, capped));
    }

    private static InvoiceRequest request(InvoiceCategory category, long amount, PaymentMode mode, Integer percent, Boolean capped) {
        return new InvoiceRequest(category, "Seller", null, "INV-1", LocalDate.of(2024, 10, 1),
                BigDecimal.valueOf(amount), null, mode, false, percent, capped, null, null, null);
    }

    private static TaxProfile salaried(long gross, long basic, long hra, Boolean metro) {
        return new TaxProfile("fy2024-25", AgeGroup.BELOW_60, true, metro, null,
                new Income(Money.rupees(gross), null, null, null, Money.rupees(basic), Money.rupees(hra),
                        null, null, null, null, null, null, false, null),
                Deductions.none(), null, null);
    }
}
