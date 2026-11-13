package com.mark1.tax.filing;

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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FilingTest {

    private final TaxRulesCatalog catalog = new TaxRulesCatalog();
    private final TaxRules fy2025 = catalog.require("fy2025-26");
    private final TaxCalculator calculator = new TaxCalculator();
    private final ItrAdvisor advisor = new ItrAdvisor(calculator);
    private final ArrearsRelief arrears = new ArrearsRelief(calculator);

    @Test
    void salaryOnlyFilesItr1() {
        ItrAdvisor.Suggestion suggestion = advisor.suggest(salary(1500000), fy2025);

        assertThat(suggestion.form()).isEqualTo("ITR-1");
        assertThat(suggestion.name()).isEqualTo("Sahaj");
        assertThat(suggestion.unanswered()).contains("companyDirector", "shortTermCapitalGains");
    }

    @Test
    void capitalGainsDirectorshipAndForeignAssetsNeedItr2() {
        ItrAdvisor.Suggestion gains = advisor.suggest(salary(1500000).withReturnFacts(facts(false, true, null, null)), fy2025);
        assertThat(gains.form()).isEqualTo("ITR-2");
        assertThat(gains.notSimpler()).anyMatch(line -> line.contains("short-term capital gains"));

        ItrAdvisor.Suggestion bigLtcg = advisor.suggest(salary(1500000).withReturnFacts(facts(false, false, Money.rupees(200000), null)), fy2025);
        assertThat(bigLtcg.form()).isEqualTo("ITR-2");

        ItrAdvisor.Suggestion director = advisor.suggest(salary(1500000).withReturnFacts(facts(true, false, null, null)), fy2025);
        assertThat(director.form()).isEqualTo("ITR-2");

        ItrAdvisor.Suggestion rich = advisor.suggest(salary(6000000), fy2025);
        assertThat(rich.form()).isEqualTo("ITR-2");
    }

    @Test
    void businessIncomePicksItr4OrItr3() {
        ItrAdvisor.Suggestion presumptive = advisor.suggest(salary(1500000)
                .withReturnFacts(facts(false, false, null, ReturnFacts.BusinessIncome.PRESUMPTIVE)), fy2025);
        assertThat(presumptive.form()).isEqualTo("ITR-4");

        ItrAdvisor.Suggestion presumptiveWithGains = advisor.suggest(salary(1500000)
                .withReturnFacts(facts(false, true, null, ReturnFacts.BusinessIncome.PRESUMPTIVE)), fy2025);
        assertThat(presumptiveWithGains.form()).isEqualTo("ITR-3");

        ItrAdvisor.Suggestion regular = advisor.suggest(salary(1500000)
                .withReturnFacts(facts(false, false, null, ReturnFacts.BusinessIncome.REGULAR)), fy2025);
        assertThat(regular.form()).isEqualTo("ITR-3");
    }

    @Test
    void arrearsReliefIsTheExtraTaxNowLessTheExtraTaxInTheEarlierYear() {
        // ₹1,00,000 of 2023-24 arrears: that year stays within the 87A rebate, this year it is taxed at 20% plus cess.
        ArrearsRelief.Result result = relief(100000);

        ArrearsRelief.EarlierYear earlier = result.earlierYears().get(0);
        assertThat(earlier.taxWithout()).isEqualByComparingTo("0");
        assertThat(earlier.extraTax()).isEqualByComparingTo("0");
        assertThat(newRegime(result).extraTaxThisYear()).isEqualByComparingTo("20800");
        assertThat(newRegime(result).relief()).isEqualByComparingTo("20800");
        assertThat(result.section()).isEqualTo("89(1)");
    }

    @Test
    void noArrearsReliefWhenTheEarlierYearWouldHaveCostMore() {
        // ₹3,00,000 pushes 2023-24 into the old regime's 20% slab: ₹54,600 extra then against ₹53,300 now.
        ArrearsRelief.Result result = relief(300000);

        assertThat(result.earlierYears().get(0).extraTax()).isEqualByComparingTo("54600");
        assertThat(newRegime(result).extraTaxThisYear()).isEqualByComparingTo("53300");
        assertThat(newRegime(result).relief()).isEqualByComparingTo("0");
    }

    private ArrearsRelief.Result relief(long amount) {
        ArrearsRelief.Entry entry = new ArrearsRelief.Entry("fy2023-24", Money.rupees(amount), Money.rupees(400000), Regime.OLD);
        return arrears.calculate(salary(1800000), fy2025,
                List.of(new ArrearsRelief.Resolved(entry, catalog.require("fy2023-24"), Money.rupees(400000), Regime.OLD)));
    }

    private static ArrearsRelief.RegimeRelief newRegime(ArrearsRelief.Result result) {
        return result.regimes().stream().filter(r -> r.regime() == Regime.NEW).findFirst().orElseThrow();
    }

    private static ReturnFacts facts(boolean director, boolean shortTerm, BigDecimal ltcg, ReturnFacts.BusinessIncome business) {
        return new ReturnFacts(director, false, false, shortTerm, ltcg, false, business, null, null, false, false, false);
    }

    private static TaxProfile salary(long gross) {
        return new TaxProfile("fy2025-26", AgeGroup.BELOW_60, true, false, null,
                new Income(Money.rupees(gross), null, null, null, null, null, null, null, null, null, null, null, false, null),
                Deductions.none(), null, null);
    }
}
