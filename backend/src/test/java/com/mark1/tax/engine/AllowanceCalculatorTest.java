package com.mark1.tax.engine;

import com.mark1.tax.rules.TaxRulesCatalog;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AllowanceCalculatorTest {

    private static TaxRulesCatalog rules;
    private static TaxCalculator calculator;

    @BeforeAll
    static void setUp() {
        rules = new TaxRulesCatalog();
        calculator = new TaxCalculator();
    }

    @Test
    void childrenEducationUsesEachYearsLimitAndOnlyTheOldRegime() {
        Allowances allowances = new Allowances(rupees(80000), 2, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null);

        AllowanceCalculator.Result tax2026 = calculate("ty2026-27", 1500000, allowances, false);
        assertThat(tax2026.oldRegime()).isEqualByComparingTo("72000");
        assertThat(tax2026.newRegime()).isEqualByComparingTo("0");

        AllowanceCalculator.Result fy2025 = calculate("fy2025-26", 1500000, allowances, false);
        assertThat(fy2025.oldRegime()).isEqualByComparingTo("2400");
    }

    @Test
    void onlyTwoChildrenCount() {
        Allowances allowances = new Allowances(null, null, rupees(400000), 3, null, null, null, null, null, null,
                null, null, null, null, null, null, null);

        assertThat(calculate("ty2026-27", 2000000, allowances, false).oldRegime()).isEqualByComparingTo("216000");
    }

    @Test
    void mealVouchersAreTaxFreeInBothRegimesUpToThePerMealLimit() {
        Allowances meals = new Allowances(null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, rupees(60000), null, null);

        AllowanceCalculator.Result tax2026 = calculate("ty2026-27", 1500000, meals, false);
        assertThat(tax2026.newRegime()).isEqualByComparingTo("52800");
        assertThat(tax2026.oldRegime()).isEqualByComparingTo("52800");

        assertThat(calculate("fy2025-26", 1500000, meals, false).newRegime()).isEqualByComparingTo("13200");
    }

    @Test
    void conveyanceIsExemptUpToWhatWasSpentInBothRegimes() {
        Allowances conveyance = new Allowances(null, null, null, null, null, null, null, null, null,
                new Allowances.Spent(rupees(50000), rupees(30000)), null, null, null, null, null, null, null);

        AllowanceCalculator.Result result = calculate("fy2025-26", 1200000, conveyance, false);
        assertThat(result.oldRegime()).isEqualByComparingTo("30000");
        assertThat(result.newRegime()).isEqualByComparingTo("30000");
    }

    @Test
    void uniformNeedsTheAmountSpent() {
        Allowances uniform = new Allowances(null, null, null, null, new Allowances.Spent(rupees(20000), null), null, null,
                null, null, null, null, null, null, null, null, null, null);

        AllowanceCalculator.Result result = calculate("fy2025-26", 1200000, uniform, false);
        assertThat(result.oldRegime()).isEqualByComparingTo("0");
        assertThat(result.lines().get(0).note()).contains("actually spent");
    }

    @Test
    void giftsAreNilOnlyBelowTheLimit() {
        assertThat(calculate("ty2026-27", 1200000, gifts(14000), false).newRegime()).isEqualByComparingTo("14000");
        assertThat(calculate("ty2026-27", 1200000, gifts(15000), false).newRegime()).isEqualByComparingTo("0");
        assertThat(calculate("fy2025-26", 1200000, gifts(6000), false).newRegime()).isEqualByComparingTo("0");
    }

    @Test
    void disabledTransportDependsOnMetroFrom2026() {
        Allowances transport = new Allowances(null, null, null, null, null, null, null, null, null, null, null,
                rupees(200000), null, null, null, null, null);

        assertThat(calculate("ty2026-27", 1500000, transport, true).newRegime()).isEqualByComparingTo("180000");
        assertThat(calculate("ty2026-27", 1500000, transport, false).newRegime()).isEqualByComparingTo("96000");
        assertThat(calculate("fy2025-26", 1500000, transport, true).newRegime()).isEqualByComparingTo("38400");
    }

    @Test
    void areaAllowancesUseFixedLimitsOrShareOfBasicPay() {
        Allowances siachen = area(new Allowances.AreaAllowance(Allowances.AreaKind.SIACHEN, rupees(600000), 6));
        assertThat(calculate("ty2026-27", 2000000, siachen, false).oldRegime()).isEqualByComparingTo("255000");
        assertThat(calculate("ty2026-27", 2000000, siachen, false).newRegime()).isEqualByComparingTo("0");

        Allowances island = area(new Allowances.AreaAllowance(Allowances.AreaKind.ISLAND_DIFFICULT, rupees(200000), null));
        TaxProfile withBasic = profile("ty2026-27", 2000000, island, false, 600000, 0);
        assertThat(AllowanceCalculator.calculate(withBasic, rules.require("ty2026-27")).oldRegime()).isEqualByComparingTo("96000");
    }

    @Test
    void remoteLocalityCannotStackWithFieldArea() {
        Allowances both = new Allowances(null, null, null, null, null, null, null, null, null, null, null, null, null,
                List.of(new Allowances.AreaAllowance(Allowances.AreaKind.FIELD_AREA, rupees(100000), null),
                        new Allowances.AreaAllowance(Allowances.AreaKind.REMOTE_LOCALITY_1, rupees(50000), null)),
                null, null, null);

        assertThat(calculate("ty2026-27", 2000000, both, false).oldRegime()).isEqualByComparingTo("100000");
    }

    @Test
    void allowanceNotListedForTheYearIsTaxable() {
        Allowances remote = area(new Allowances.AreaAllowance(Allowances.AreaKind.REMOTE_LOCALITY_1, rupees(50000), null));

        AllowanceCalculator.Result result = calculate("fy2025-26", 2000000, remote, false);
        assertThat(result.oldRegime()).isEqualByComparingTo("0");
        assertThat(result.lines().get(0).note()).contains("Not a listed allowance");
    }

    @Test
    void newRegimeTaxDropsByTheMealExemption() {
        Allowances meals = new Allowances(null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, rupees(52800), null, null);
        TaxProfile plain = profile("ty2026-27", 1500000, Allowances.none(), false, 0, 0);
        TaxProfile withMeals = plain.withAllowances(meals);

        TaxResult before = calculator.calculate(plain, rules.require("ty2026-27"), Regime.NEW);
        TaxResult after = calculator.calculate(withMeals, rules.require("ty2026-27"), Regime.NEW);
        assertThat(after.exemptions()).isEqualByComparingTo("52800");
        assertThat(before.taxableIncome().subtract(after.taxableIncome())).isEqualByComparingTo("52800");
        assertThat(after.totalTaxLiability()).isLessThan(before.totalTaxLiability());
    }

    @Test
    void form16ExemptionsAndAllowanceDetailsAreNotCountedTwice() {
        Allowances education = new Allowances(rupees(80000), 2, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null);
        TaxProfile profile = profile("ty2026-27", 1500000, education, false, 0, 50000);

        TaxResult old = calculator.calculate(profile, rules.require("ty2026-27"), Regime.OLD);
        assertThat(old.exemptions()).isEqualByComparingTo("72000");
        assertThat(old.notes()).anyMatch(note -> note.contains("nothing is counted twice"));
    }

    private static Allowances gifts(long amount) {
        return new Allowances(null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, rupees(amount));
    }

    private static Allowances area(Allowances.AreaAllowance entry) {
        return new Allowances(null, null, null, null, null, null, null, null, null, null, null, null, null,
                List.of(entry), null, null, null);
    }

    private static AllowanceCalculator.Result calculate(String year, long salary, Allowances allowances, boolean metro) {
        return AllowanceCalculator.calculate(profile(year, salary, allowances, metro, 0, 0), rules.require(year));
    }

    private static TaxProfile profile(String year, long salary, Allowances allowances, boolean metro, long basic, long otherExemptions) {
        Income income = new Income(rupees(salary), null, null, null, rupees(basic), null, null, null, null,
                rupees(otherExemptions), null, null, false, null);
        return new TaxProfile(year, AgeGroup.BELOW_60, true, metro, null, income, Deductions.none(), null, null,
                null, null, null, allowances);
    }

    private static BigDecimal rupees(long amount) {
        return Money.rupees(amount);
    }
}
