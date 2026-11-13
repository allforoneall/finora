package com.mark1.tax.filing;

import com.mark1.tax.engine.AgeGroup;
import com.mark1.tax.engine.Income;
import com.mark1.tax.engine.Money;
import com.mark1.tax.engine.Regime;
import com.mark1.tax.engine.TaxCalculator;
import com.mark1.tax.engine.TaxProfile;
import com.mark1.tax.rules.TaxRules;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Relief under section 89(1) (157 in the 2025 Act) when salary arrears are taxed this year at a higher rate than they
 * would have been in the years they belong to. Follows the Form 10E working.
 */
@Component
public class ArrearsRelief {

    private final TaxCalculator calculator;

    public ArrearsRelief(TaxCalculator calculator) {
        this.calculator = calculator;
    }

    public record Request(@NotEmpty @Valid List<Entry> entries) {
    }

    /**
     * @param taxableIncome that year's taxable income before the arrears; taken from the saved profile when null
     * @param regime        the regime used that year; taken from the saved profile when null
     */
    public record Entry(@NotBlank String year, @NotNull @DecimalMin("1") BigDecimal amount, BigDecimal taxableIncome,
                        Regime regime) {
    }

    /** An earlier year, with the figures that year's tax is recomputed from. */
    public record EarlierYear(String year, String displayName, BigDecimal arrears, BigDecimal taxableIncome, Regime regime,
                              BigDecimal taxWithout, BigDecimal taxWith, BigDecimal extraTax) {
    }

    public record RegimeRelief(Regime regime, BigDecimal taxWithArrears, BigDecimal taxWithoutArrears,
                               BigDecimal extraTaxThisYear, BigDecimal extraTaxEarlierYears, BigDecimal relief) {
    }

    public record Result(String year, String section, BigDecimal arrears, List<RegimeRelief> regimes,
                         List<EarlierYear> earlierYears, List<String> notes) {
    }

    /** An earlier year resolved to its rules and figures. */
    record Resolved(Entry entry, TaxRules rules, BigDecimal taxableIncome, Regime regime) {
    }

    public Result calculate(TaxProfile current, TaxRules rules, List<Resolved> earlier) {
        BigDecimal arrears = earlier.stream().map(r -> Money.roundRupee(r.entry().amount())).reduce(Money.ZERO, BigDecimal::add);

        List<EarlierYear> years = new ArrayList<>();
        BigDecimal extraEarlier = Money.ZERO;
        for (Resolved r : earlier) {
            BigDecimal amount = Money.roundRupee(r.entry().amount());
            BigDecimal without = taxOn(r.taxableIncome(), current.ageGroup(), current.residentTaxpayer(), r.rules(), r.regime());
            BigDecimal with = taxOn(r.taxableIncome().add(amount), current.ageGroup(), current.residentTaxpayer(), r.rules(), r.regime());
            BigDecimal extra = with.subtract(without);
            extraEarlier = extraEarlier.add(extra);
            years.add(new EarlierYear(r.rules().id(), r.rules().displayName(), amount, r.taxableIncome(), r.regime(),
                    without, with, extra));
        }

        TaxProfile withoutArrears = current.withIncome(lessSalary(current.income(), arrears));
        List<RegimeRelief> regimes = new ArrayList<>();
        for (Regime regime : List.of(Regime.OLD, Regime.NEW)) {
            BigDecimal with = calculator.calculate(current, rules, regime).totalTaxLiability();
            BigDecimal without = calculator.calculate(withoutArrears, rules, regime).totalTaxLiability();
            BigDecimal extraNow = with.subtract(without);
            regimes.add(new RegimeRelief(regime, with, without, extraNow, extraEarlier,
                    Money.max(Money.ZERO, extraNow.subtract(extraEarlier))));
        }

        List<String> notes = new ArrayList<>();
        notes.add("Assumes the arrears of " + Money.format(arrears) + " are already inside this year's salary on your Form 16.");
        notes.add("File Form 10E on the e-filing portal before you file the return. Without it the relief is refused and you get a notice.");
        notes.add("Relief is the extra tax caused by receiving the arrears this year, minus the extra tax they would have caused in the years they belong to. It is nil if that comes out negative.");
        if (earlier.stream().anyMatch(r -> r.regime() != current.selectedRegime() && current.selectedRegime() != null)) {
            notes.add("Each earlier year is worked out in the regime you used that year.");
        }
        notes.add("Estimates only. Confirm the Form 10E figures before filing.");
        return new Result(rules.id(), rules.label("arrearsRelief"), arrears, List.copyOf(regimes), List.copyOf(years), List.copyOf(notes));
    }

    private BigDecimal taxOn(BigDecimal taxableIncome, AgeGroup age, boolean resident, TaxRules rules, Regime regime) {
        Income income = new Income(null, null, null, null, null, null, null, null, null, null, null, null, false, taxableIncome);
        TaxProfile profile = new TaxProfile(rules.id(), age, resident, null, regime, income, null, null, null);
        return calculator.calculate(profile, rules, regime).totalTaxLiability();
    }

    private static Income lessSalary(Income i, BigDecimal arrears) {
        BigDecimal fromMain = Money.min(arrears, i.salarySection17_1());
        BigDecimal fromOthers = Money.min(arrears.subtract(fromMain), i.salaryFromOtherEmployers());
        return new Income(i.salarySection17_1().subtract(fromMain), i.perquisites(), i.profitsInLieu(),
                i.salaryFromOtherEmployers().subtract(fromOthers), i.basicPlusDa(), i.hraReceived(), i.rentPaid(),
                i.hraExemption(), i.ltaExemption(), i.otherExemptions(), i.professionalTax(), i.houseProperty(),
                i.housePropertyLetOut(), i.otherIncome());
    }
}
