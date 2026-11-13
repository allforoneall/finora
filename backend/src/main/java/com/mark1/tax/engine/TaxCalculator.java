package com.mark1.tax.engine;

import com.mark1.tax.rules.TaxRules;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Component
public class TaxCalculator {

    private static final BigDecimal TEN_PERCENT = new BigDecimal("0.10");
    private static final BigDecimal FORTY_PERCENT = new BigDecimal("0.40");
    private static final BigDecimal FIFTY_PERCENT = new BigDecimal("0.50");

    public TaxComparison compare(TaxProfile profile, TaxRules rules) {
        TaxResult oldRegime = calculate(profile, rules, Regime.OLD);
        TaxResult newRegime = calculate(profile, rules, Regime.NEW);
        Regime recommended = oldRegime.totalTaxLiability().compareTo(newRegime.totalTaxLiability()) <= 0
                ? Regime.OLD
                : Regime.NEW;
        Regime selected = profile.selectedRegime() == null ? recommended : profile.selectedRegime();
        BigDecimal recommendedTax = recommended == Regime.OLD
                ? oldRegime.totalTaxLiability()
                : newRegime.totalTaxLiability();
        BigDecimal selectedTax = selected == Regime.OLD
                ? oldRegime.totalTaxLiability()
                : newRegime.totalTaxLiability();
        return new TaxComparison(
                rules.id(),
                oldRegime,
                newRegime,
                recommended,
                selected,
                selectedTax.subtract(recommendedTax)
        );
    }

    public TaxResult calculate(TaxProfile profile, TaxRules rules, Regime regime) {
        Income income = profile.income();
        BigDecimal gross = income.grossSalary();
        AllowanceCalculator.Result allowances = AllowanceCalculator.calculate(profile, rules);
        BigDecimal exemptions = regime == Regime.OLD
                ? exemptions(profile, allowances)
                : Money.min(gross, allowances.newRegime());
        BigDecimal afterExemption = Money.max(Money.ZERO, gross.subtract(exemptions));
        BigDecimal standardDeduction = Money.min(rules.standardDeduction(regime), afterExemption);
        BigDecimal professionalTax = regime == Regime.OLD
                ? Money.min(income.professionalTax(), afterExemption.subtract(standardDeduction))
                : Money.ZERO;
        BigDecimal incomeFromSalary = afterExemption.subtract(standardDeduction).subtract(professionalTax);
        BigDecimal houseProperty = houseProperty(profile, rules, regime);
        BigDecimal grossTotal = incomeFromSalary.add(houseProperty).add(income.otherIncome());
        BigDecimal otherChapterVia = chapterVia(profile, rules, regime);
        BigDecimal rentDeduction = regime == Regime.OLD
                ? rentWithoutHra(income, rules, grossTotal.subtract(otherChapterVia))
                : Money.ZERO;
        BigDecimal chapterVia = otherChapterVia.add(rentDeduction);
        BigDecimal taxable = Money.roundToNearestTen(Money.max(Money.ZERO, grossTotal.subtract(chapterVia)));

        BigDecimal slabTax = SlabCalculator.tax(taxable, rules.slabs(regime, profile.ageGroup()));
        Relief relief = relief(taxable, slabTax, rules.rebate(regime), profile.residentTaxpayer(), regime);
        BigDecimal surcharge = surcharge(profile, rules, regime, taxable, relief.taxAfterRelief());
        BigDecimal taxPlusSurcharge = relief.taxAfterRelief().add(surcharge);
        BigDecimal cess = Money.roundRupee(taxPlusSurcharge.multiply(rules.cessRate()));
        BigDecimal beforeRounding = taxPlusSurcharge.add(cess);
        BigDecimal total = Money.roundToNearestTen(beforeRounding);
        BigDecimal balance = total.subtract(profile.tds());
        BigDecimal difference = profile.formDeclaredTax() == null
                ? null
                : total.subtract(profile.formDeclaredTax());

        List<String> notes = new ArrayList<>();
        if (income.salaryFromOtherEmployers().signum() > 0) {
            notes.add("Salary from another employer is included. This certificate's TDS does not include tax that employer already deducted.");
        }
        if (profile.metro() == null && income.hraReceived().signum() > 0) {
            notes.add("Metro city was not set, so any rent exemption uses the 40% non-metro limit.");
        }
        if (regime == Regime.OLD && allowances.oldRegime().signum() > 0 && income.otherExemptions().signum() > 0) {
            notes.add("Form 16 already lists " + Money.format(income.otherExemptions()) + " of other exemptions and your allowance details come to "
                    + Money.format(allowances.oldRegime()) + "; the larger is used, so nothing is counted twice.");
        }
        if (rentDeduction.signum() > 0) {
            notes.add("Includes " + Money.format(rentDeduction) + " under section " + rules.label("rentWithoutHra")
                    + " for rent, because your salary has no HRA. File the rent declaration (Form 10BA) on the e-filing portal before the return.");
        }
        if (difference != null && difference.abs().compareTo(Money.rupees(10)) > 0) {
            notes.add("Computed tax differs from the Form 16 figure by " + Money.format(difference.abs()) + ".");
        }

        return new TaxResult(
                regime,
                gross,
                exemptions,
                standardDeduction,
                professionalTax,
                incomeFromSalary,
                houseProperty,
                income.otherIncome(),
                grossTotal,
                chapterVia,
                rentDeduction,
                taxable,
                slabTax,
                relief.rebate(),
                relief.marginalRelief(),
                surcharge,
                cess,
                total.subtract(beforeRounding),
                total,
                profile.tds(),
                balance,
                difference,
                List.copyOf(notes)
        );
    }

    /**
     * Old regime. Itemised allowances and Form 16's own figures describe the same money, so each pair counts
     * once, at the larger of the two.
     */
    private static BigDecimal exemptions(TaxProfile profile, AllowanceCalculator.Result allowances) {
        Income income = profile.income();
        BigDecimal hra = income.rentPaid().signum() > 0 && income.basicPlusDa().signum() > 0 && income.hraReceived().signum() > 0
                ? hraExemption(income, Boolean.TRUE.equals(profile.metro()))
                : income.hraExemption();
        BigDecimal lta = income.ltaExemption().max(allowances.leaveTravel());
        BigDecimal other = income.otherExemptions().max(allowances.oldRegime());
        return Money.min(income.grossSalary(), hra.add(lta).add(other));
    }

    /** Salary includes HRA, so rent goes through the HRA exemption rather than section 80GG. */
    public static boolean hasHra(Income income) {
        return income.hraReceived().signum() > 0 || income.hraExemption().signum() > 0;
    }

    public static BigDecimal hraExemption(Income income, boolean metro) {
        BigDecimal salary = income.basicPlusDa();
        if (salary.signum() == 0 || income.rentPaid().signum() == 0) {
            return Money.ZERO;
        }
        BigDecimal rentMinusTen = income.rentPaid().subtract(salary.multiply(TEN_PERCENT));
        BigDecimal cityLimit = salary.multiply(metro ? FIFTY_PERCENT : FORTY_PERCENT);
        BigDecimal exemption = income.hraReceived().min(Money.max(Money.ZERO, rentMinusTen)).min(cityLimit);
        return Money.roundRupee(exemption);
    }

    /**
     * Section 80GG: rent paid by someone whose salary has no HRA. Least of rent minus 10% of total income,
     * the monthly cap for twelve months, and 25% of total income, where total income is before this deduction.
     */
    public static BigDecimal rentWithoutHra(Income income, TaxRules rules, BigDecimal totalIncomeBefore) {
        if (income.rentPaid().signum() == 0 || hasHra(income)) {
            return Money.ZERO;
        }
        BigDecimal total = Money.max(Money.ZERO, totalIncomeBefore);
        BigDecimal rentMinusTen = income.rentPaid().subtract(total.multiply(TEN_PERCENT));
        BigDecimal yearlyCap = rules.limits().rentWithoutHraMonthly().multiply(BigDecimal.valueOf(12));
        BigDecimal quarter = Money.percent(total, 25);
        return Money.roundRupee(Money.max(Money.ZERO, rentMinusTen.min(yearlyCap).min(quarter)));
    }

    private static BigDecimal houseProperty(TaxProfile profile, TaxRules rules, Regime regime) {
        BigDecimal house = profile.income().houseProperty();
        if (regime == Regime.NEW && !profile.income().housePropertyLetOut()) {
            return Money.ZERO;
        }
        if (house.signum() < 0) {
            // In the new regime a house-property loss cannot be set off against other income.
            return regime == Regime.NEW ? Money.ZERO : house.max(rules.limits().housePropertyLossSetOff().negate());
        }
        return house;
    }

    private static BigDecimal chapterVia(TaxProfile profile, TaxRules rules, Regime regime) {
        Deductions claimed = profile.deductions();
        BigDecimal familyPension = Money.min(claimed.familyPension(), rules.limits().familyPension());
        BigDecimal employerNps = employerNps(profile, rules, regime);
        if (regime == Regime.NEW) {
            return familyPension.add(employerNps).add(claimed.section80CCH());
        }
        BigDecimal section80c = Money.min(
                claimed.section80C().add(claimed.section80CCC()).add(claimed.section80CCD1()),
                rules.limits().section80cCombined());
        BigDecimal additionalNps = Money.min(claimed.section80CCD1B(), rules.limits().section80ccd1b());
        BigDecimal health = Money.min(
                claimed.section80D(),
                rules.section80dLimit(claimed.selfSenior(), claimed.parentsCovered(), claimed.parentsSenior()));
        BigDecimal savingsInterest = Money.min(
                claimed.section80TTA(),
                profile.ageGroup() == AgeGroup.BELOW_60 ? rules.limits().section80tta() : rules.limits().section80ttb());
        return section80c
                .add(additionalNps)
                .add(employerNps)
                .add(claimed.section80CCH())
                .add(health)
                .add(claimed.section80E())
                .add(claimed.section80G())
                .add(savingsInterest)
                .add(familyPension)
                .add(ownDisability(profile, rules))
                .add(claimed.other());
    }

    /** Section 80U: a flat amount for a certified disability, whatever was spent. Old regime only. */
    public static BigDecimal ownDisability(TaxProfile profile, TaxRules rules) {
        return switch (profile.disability()) {
            case NONE -> Money.ZERO;
            case DISABLED -> rules.limits().disability();
            case SEVERE -> rules.limits().severeDisability();
        };
    }

    static BigDecimal employerNps(TaxProfile profile, TaxRules rules, Regime regime) {
        BigDecimal claimed = profile.deductions().section80CCD2();
        if (profile.income().basicPlusDa().signum() > 0) {
            BigDecimal percentCap = Money.roundRupee(Money.percent(profile.income().basicPlusDa(),
                    rules.employerNpsPercent(regime, profile.government())));
            claimed = Money.min(claimed, percentCap);
        }
        return Money.min(claimed, rules.employerContributionCap());
    }

    /** Section 87A rebate. Marginal relief just above the limit exists only in the new regime (115BAC). */
    private static Relief relief(BigDecimal taxableIncome, BigDecimal slabTax, TaxRules.Rebate rebate, boolean resident,
                                 Regime regime) {
        if (!resident || slabTax.signum() == 0) {
            return new Relief(slabTax, Money.ZERO, Money.ZERO);
        }
        if (taxableIncome.compareTo(rebate.incomeLimit()) <= 0) {
            BigDecimal applied = Money.min(slabTax, rebate.maxAmount());
            return new Relief(slabTax.subtract(applied), applied, Money.ZERO);
        }
        if (regime == Regime.OLD) {
            return new Relief(slabTax, Money.ZERO, Money.ZERO);
        }
        BigDecimal excessIncome = taxableIncome.subtract(rebate.incomeLimit());
        if (slabTax.compareTo(excessIncome) > 0) {
            return new Relief(excessIncome, Money.ZERO, slabTax.subtract(excessIncome));
        }
        return new Relief(slabTax, Money.ZERO, Money.ZERO);
    }

    private BigDecimal surcharge(TaxProfile profile, TaxRules rules, Regime regime, BigDecimal income, BigDecimal taxAfterRelief) {
        TaxRules.SurchargeBand band = null;
        int previousPercent = 0;
        for (TaxRules.SurchargeBand candidate : rules.surcharge(regime)) {
            boolean aboveFloor = income.compareTo(candidate.above()) > 0;
            boolean withinCap = candidate.upTo() == null || income.compareTo(candidate.upTo()) <= 0;
            if (aboveFloor && withinCap) {
                band = candidate;
                break;
            }
            if (aboveFloor) {
                previousPercent = candidate.percent();
            }
        }
        if (band == null || band.percent() == 0) {
            return Money.ZERO;
        }
        BigDecimal surcharge = Money.roundRupee(Money.percent(taxAfterRelief, band.percent()));
        BigDecimal taxAtThreshold = taxAfterRebateOnly(profile, rules, regime, band.above());
        BigDecimal previousSurcharge = Money.roundRupee(Money.percent(taxAtThreshold, previousPercent));
        BigDecimal cap = taxAtThreshold.add(previousSurcharge).add(income.subtract(band.above()));
        BigDecimal withSurcharge = taxAfterRelief.add(surcharge);
        if (withSurcharge.compareTo(cap) > 0) {
            surcharge = Money.max(Money.ZERO, cap.subtract(taxAfterRelief));
        }
        return surcharge.setScale(0, RoundingMode.HALF_UP);
    }

    private BigDecimal taxAfterRebateOnly(TaxProfile profile, TaxRules rules, Regime regime, BigDecimal income) {
        BigDecimal slab = SlabCalculator.tax(income, rules.slabs(regime, profile.ageGroup()));
        return relief(income, slab, rules.rebate(regime), profile.residentTaxpayer(), regime).taxAfterRelief();
    }

    private record Relief(BigDecimal taxAfterRelief, BigDecimal rebate, BigDecimal marginalRelief) {
    }
}
