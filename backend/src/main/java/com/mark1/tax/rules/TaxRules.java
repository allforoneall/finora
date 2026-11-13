package com.mark1.tax.rules;

import com.mark1.tax.engine.AgeGroup;
import com.mark1.tax.engine.Allowances;
import com.mark1.tax.engine.Money;
import com.mark1.tax.engine.Regime;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record TaxRules(
        String id,
        String displayName,
        String assessmentYear,
        String act,
        int cessPercent,
        BigDecimal standardDeductionOld,
        BigDecimal standardDeductionNew,
        int employerNpsPercentOld,
        int employerNpsPercentNew,
        /** Central or state government employers, in both regimes. */
        int employerNpsPercentGovernment,
        BigDecimal employerContributionCap,
        Rebate rebateOld,
        Rebate rebateNew,
        List<Slab> newSlabs,
        Map<AgeGroup, List<Slab>> oldSlabs,
        List<SurchargeBand> surchargeNew,
        List<SurchargeBand> surchargeOld,
        Limits limits,
        AllowanceLimits allowances,
        List<String> hraMetroCities,
        Map<String, String> sectionLabels
) {

    public BigDecimal standardDeduction(Regime regime) {
        return regime == Regime.NEW ? standardDeductionNew : standardDeductionOld;
    }

    public int employerNpsPercent(Regime regime) {
        return regime == Regime.NEW ? employerNpsPercentNew : employerNpsPercentOld;
    }

    public int employerNpsPercent(Regime regime, boolean governmentEmployer) {
        return governmentEmployer ? Math.max(employerNpsPercentGovernment, employerNpsPercent(regime)) : employerNpsPercent(regime);
    }

    /** Income-tax Act 1961 years; the 2025 Act starts with tax year 2026-27. */
    public boolean act1961() {
        return "1961".equals(act);
    }

    public Rebate rebate(Regime regime) {
        return regime == Regime.NEW ? rebateNew : rebateOld;
    }

    public List<Slab> slabs(Regime regime, AgeGroup ageGroup) {
        if (regime == Regime.NEW) {
            return newSlabs;
        }
        return oldSlabs.getOrDefault(ageGroup, oldSlabs.get(AgeGroup.BELOW_60));
    }

    public List<SurchargeBand> surcharge(Regime regime) {
        return regime == Regime.NEW ? surchargeNew : surchargeOld;
    }

    public String label(String key) {
        return sectionLabels.getOrDefault(key, key);
    }

    /** "Delhi, Mumbai, Kolkata or Chennai". */
    public String metroCityList() {
        int last = hraMetroCities.size() - 1;
        if (last < 1) {
            return String.join("", hraMetroCities);
        }
        return String.join(", ", hraMetroCities.subList(0, last)) + " or " + hraMetroCities.get(last);
    }

    public BigDecimal cessRate() {
        return BigDecimal.valueOf(cessPercent).movePointLeft(2);
    }

    public BigDecimal section80dLimit(boolean selfSenior, boolean parentsCovered, boolean parentsSenior) {
        BigDecimal self = selfSenior ? limits.section80dSelfSenior() : limits.section80dSelf();
        if (!parentsCovered) {
            return self;
        }
        BigDecimal parents = parentsSenior ? limits.section80dParentsSenior() : limits.section80dParents();
        return Money.min(self.add(parents), limits.section80dMax());
    }

    public record Slab(BigDecimal upTo, int percent) {
    }

    public record Rebate(BigDecimal incomeLimit, BigDecimal maxAmount) {
    }

    public record SurchargeBand(BigDecimal above, BigDecimal upTo, int percent) {
    }

    public record Limits(
            BigDecimal section80cCombined,
            BigDecimal section80ccd1b,
            BigDecimal section80dSelf,
            BigDecimal section80dSelfSenior,
            BigDecimal section80dParents,
            BigDecimal section80dParentsSenior,
            BigDecimal section80dMax,
            BigDecimal section80tta,
            BigDecimal section80ttb,
            BigDecimal housePropertyLossSetOff,
            BigDecimal selfOccupiedInterest,
            BigDecimal familyPension,
            BigDecimal preventiveCheckup,
            BigDecimal donationCashLimit,
            int donationQualifyingPercent,
            BigDecimal evLoanInterest,
            BigDecimal specifiedDisease,
            BigDecimal specifiedDiseaseSenior,
            BigDecimal rentWithoutHraMonthly,
            BigDecimal disability,
            BigDecimal severeDisability,
            BigDecimal repairLoanInterest,
            BigDecimal firstHomeLoanInterest,
            BigDecimal affordableHomeLoanInterest
    ) {
    }

    /** Monthly limits for salary allowances and the nil-value limits for meals and gifts. */
    public record AllowanceLimits(
            BigDecimal childEducationMonthly,
            BigDecimal childHostelMonthly,
            int maxChildren,
            BigDecimal disabledTransportMonthly,
            BigDecimal disabledTransportMonthlyMetro,
            int transportSystemPercent,
            BigDecimal transportSystemMonthly,
            BigDecimal mealPerMeal,
            BigDecimal giftNilBelow,
            Map<Allowances.AreaKind, BigDecimal> areaMonthly,
            Map<Allowances.AreaKind, Integer> areaPercentOfBasic
    ) {
    }
}
