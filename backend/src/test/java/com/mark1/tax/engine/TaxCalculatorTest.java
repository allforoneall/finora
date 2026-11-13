package com.mark1.tax.engine;

import com.mark1.tax.rules.TaxRulesCatalog;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class TaxCalculatorTest {

    private static TaxRulesCatalog rules;
    private static TaxCalculator calculator;

    @BeforeAll
    static void setUp() {
        rules = new TaxRulesCatalog();
        calculator = new TaxCalculator();
    }

    @Test
    void fy2024NewRegimeMatchesForm16AfterLegalRounding() {
        TaxResult result = calculator.calculate(sampleForm16(), rules.require("fy2024-25"), Regime.NEW);

        assertThat(result.taxableIncome()).isEqualByComparingTo("851640");
        assertThat(result.slabTax()).isEqualByComparingTo("35164");
        assertThat(result.cess()).isEqualByComparingTo("1407");
        assertThat(result.totalTaxLiability()).isEqualByComparingTo("36570");
        assertThat(result.balance()).isEqualByComparingTo("31327");
        assertThat(result.differenceFromForm()).isEqualByComparingTo("-2");
    }

    @Test
    void newRegimeIsCheaperForTheSampleForm16() {
        TaxComparison comparison = calculator.compare(sampleForm16(), rules.require("fy2024-25"));

        assertThat(comparison.recommendedRegime()).isEqualTo(Regime.NEW);
        assertThat(comparison.newRegime().totalTaxLiability())
                .isLessThan(comparison.oldRegime().totalTaxLiability());
    }

    @Test
    void fy2024RebateAndMarginalRelief() {
        TaxResult atLimit = calculator.calculate(salaryOnly("fy2024-25", 775000), rules.require("fy2024-25"), Regime.NEW);
        assertThat(atLimit.taxableIncome()).isEqualByComparingTo("700000");
        assertThat(atLimit.totalTaxLiability()).isEqualByComparingTo("0");

        TaxResult justAbove = calculator.calculate(salaryOnly("fy2024-25", 785000), rules.require("fy2024-25"), Regime.NEW);
        assertThat(justAbove.taxableIncome()).isEqualByComparingTo("710000");
        assertThat(justAbove.marginalRelief()).isEqualByComparingTo("11000");
        assertThat(justAbove.totalTaxLiability()).isEqualByComparingTo("10400");
    }

    @Test
    void fy2023NewRegimeSlabsRebateAndStandardDeduction() {
        TaxResult atLimit = calculator.calculate(salaryOnly("fy2023-24", 750000), rules.require("fy2023-24"), Regime.NEW);
        assertThat(atLimit.taxableIncome()).isEqualByComparingTo("700000");
        assertThat(atLimit.totalTaxLiability()).isEqualByComparingTo("0");

        TaxResult justAbove = calculator.calculate(salaryOnly("fy2023-24", 760000), rules.require("fy2023-24"), Regime.NEW);
        assertThat(justAbove.marginalRelief()).isEqualByComparingTo("16000");
        assertThat(justAbove.totalTaxLiability()).isEqualByComparingTo("10400");

        TaxResult tenLakh = calculator.calculate(salaryOnly("fy2023-24", 1000000), rules.require("fy2023-24"), Regime.NEW);
        assertThat(tenLakh.taxableIncome()).isEqualByComparingTo("950000");
        assertThat(tenLakh.slabTax()).isEqualByComparingTo("52500");
        assertThat(tenLakh.totalTaxLiability()).isEqualByComparingTo("54600");
    }

    @Test
    void fy2025RebateCoversIncomeUpToTwelveLakh() {
        TaxResult atLimit = calculator.calculate(salaryOnly("fy2025-26", 1275000), rules.require("fy2025-26"), Regime.NEW);
        assertThat(atLimit.taxableIncome()).isEqualByComparingTo("1200000");
        assertThat(atLimit.totalTaxLiability()).isEqualByComparingTo("0");

        TaxResult sameNumbers = calculator.calculate(salaryOnly("ty2026-27", 1275000), rules.require("ty2026-27"), Regime.NEW);
        assertThat(sameNumbers.totalTaxLiability()).isEqualByComparingTo(atLimit.totalTaxLiability());
    }

    @Test
    void oldRegimeIgnoresNothingAboveTheCombined80cCap() {
        TaxProfile under = salaryOnly("fy2024-25", 1200000).withDeductions(Deductions.none().withSection80C(Money.rupees(150000)));
        TaxProfile over = salaryOnly("fy2024-25", 1200000).withDeductions(Deductions.none().withSection80C(Money.rupees(200000)));

        assertThat(calculator.calculate(under, rules.require("fy2024-25"), Regime.OLD).chapterViaDeductions())
                .isEqualByComparingTo(calculator.calculate(over, rules.require("fy2024-25"), Regime.OLD).chapterViaDeductions());
    }

    @Test
    void newRegimeIgnoresSection80c() {
        TaxProfile plain = salaryOnly("fy2024-25", 1200000);
        TaxProfile invested = plain.withDeductions(Deductions.none().withSection80C(Money.rupees(150000)));

        assertThat(calculator.calculate(invested, rules.require("fy2024-25"), Regime.NEW).totalTaxLiability())
                .isEqualByComparingTo(calculator.calculate(plain, rules.require("fy2024-25"), Regime.NEW).totalTaxLiability());
    }

    @Test
    void surchargeIsTenPercentAboveFiftyLakhAndCappedAtTwentyFiveOnTheNewRegime() {
        TaxResult sixtyLakh = calculator.calculate(salaryOnly("fy2025-26", 6075000), rules.require("fy2025-26"), Regime.NEW);
        assertThat(sixtyLakh.surcharge()).isEqualByComparingTo(sixtyLakh.slabTax().multiply(new BigDecimal("0.10")));

        TaxResult aboveFiveCrore = calculator.calculate(salaryOnly("fy2025-26", 60075000), rules.require("fy2025-26"), Regime.NEW);
        TaxResult oldAboveFiveCrore = calculator.calculate(salaryOnly("fy2025-26", 60050000), rules.require("fy2025-26"), Regime.OLD);
        assertThat(aboveFiveCrore.surcharge()).isEqualByComparingTo(aboveFiveCrore.slabTax().multiply(new BigDecimal("0.25")));
        assertThat(oldAboveFiveCrore.surcharge()).isGreaterThan(aboveFiveCrore.surcharge());
    }

    @Test
    void oldRegimeHasNoMarginalReliefJustAboveTheRebateLimit() {
        TaxResult result = calculator.calculate(salaryOnly("fy2025-26", 560000), rules.require("fy2025-26"), Regime.OLD);

        assertThat(result.taxableIncome()).isEqualByComparingTo("510000");
        assertThat(result.rebate()).isEqualByComparingTo("0");
        assertThat(result.marginalRelief()).isEqualByComparingTo("0");
        assertThat(result.totalTaxLiability()).isEqualByComparingTo("15080");
    }

    @Test
    void agniveerCorpusFundCountsInBothRegimes() {
        Deductions agniveer = new Deductions(null, null, null, null, null, Money.rupees(100000), null, null, null,
                null, null, null, false, false, false);
        TaxProfile profile = salaryOnly("fy2025-26", 1500000).withDeductions(agniveer);

        assertThat(calculator.calculate(profile, rules.require("fy2025-26"), Regime.NEW).chapterViaDeductions())
                .isEqualByComparingTo("100000");
        assertThat(calculator.calculate(profile, rules.require("fy2025-26"), Regime.OLD).chapterViaDeductions())
                .isEqualByComparingTo("100000");
    }

    @Test
    void newRegimeDoesNotSetOffLetOutHouseLoss() {
        TaxProfile profile = salaryOnly("fy2025-26", 1500000);
        profile = profile.withIncome(new Income(Money.rupees(1500000), null, null, null, null, null, null, null, null,
                null, null, Money.rupees(-150000), true, null));

        assertThat(calculator.calculate(profile, rules.require("fy2025-26"), Regime.NEW).houseProperty())
                .isEqualByComparingTo("0");
        assertThat(calculator.calculate(profile, rules.require("fy2025-26"), Regime.OLD).houseProperty())
                .isEqualByComparingTo("-150000");
    }

    @Test
    void governmentEmployersGetFourteenPercentEmployerNpsInTheOldRegime() {
        TaxProfile privateJob = new TaxProfile("fy2025-26", AgeGroup.BELOW_60, true, false, Regime.OLD,
                new Income(Money.rupees(2000000), null, null, null, Money.rupees(1000000), null, null, null, null, null, null, null, false, null),
                Deductions.none().withSection80CCD2(Money.rupees(140000)), null, null);
        TaxProfile government = privateJob.withGovernmentEmployer(true);

        assertThat(calculator.calculate(privateJob, rules.require("fy2025-26"), Regime.OLD).chapterViaDeductions())
                .isEqualByComparingTo("100000");
        assertThat(calculator.calculate(government, rules.require("fy2025-26"), Regime.OLD).chapterViaDeductions())
                .isEqualByComparingTo("140000");
        assertThat(calculator.calculate(privateJob, rules.require("fy2025-26"), Regime.NEW).chapterViaDeductions())
                .isEqualByComparingTo("140000");
    }

    @Test
    void ownDisabilityIsAFlatOldRegimeDeduction() {
        TaxProfile base = salaryOnly("fy2025-26", 1500000);
        TaxProfile severe = new TaxProfile(base.year(), base.ageGroup(), true, false, Regime.OLD, base.income(),
                base.deductions(), null, null, null, Disability.SEVERE, null);

        assertThat(calculator.calculate(severe, rules.require("fy2025-26"), Regime.OLD).chapterViaDeductions())
                .isEqualByComparingTo("125000");
        assertThat(calculator.calculate(severe, rules.require("fy2025-26"), Regime.NEW).chapterViaDeductions())
                .isEqualByComparingTo("0");
    }

    private static TaxProfile sampleForm16() {
        return new TaxProfile(
                "fy2024-25",
                AgeGroup.BELOW_60,
                true,
                null,
                Regime.NEW,
                new Income(Money.rupees(219336), null, null, Money.rupees(707306), Money.rupees(116668),
                        Money.rupees(58334), null, null, null, null, null, null, false, null),
                Deductions.none(),
                Money.rupees(5243),
                Money.rupees(36572)
        );
    }

    private static TaxProfile salaryOnly(String year, long grossSalary) {
        return new TaxProfile(year, AgeGroup.BELOW_60, true, false, Regime.NEW,
                new Income(Money.rupees(grossSalary), null, null, null, null, null, null, null, null, null, null, null, false, null),
                Deductions.none(), null, null);
    }
}
