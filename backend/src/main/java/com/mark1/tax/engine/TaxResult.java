package com.mark1.tax.engine;

import java.math.BigDecimal;
import java.util.List;

public record TaxResult(
        Regime regime,
        BigDecimal grossSalary,
        BigDecimal exemptions,
        BigDecimal standardDeduction,
        BigDecimal professionalTax,
        BigDecimal incomeFromSalary,
        BigDecimal houseProperty,
        BigDecimal otherIncome,
        BigDecimal grossTotalIncome,
        BigDecimal chapterViaDeductions,
        /** Section 80GG, already inside {@link #chapterViaDeductions}. */
        BigDecimal rentWithoutHra,
        BigDecimal taxableIncome,
        BigDecimal slabTax,
        BigDecimal rebate,
        BigDecimal marginalRelief,
        BigDecimal surcharge,
        BigDecimal cess,
        BigDecimal roundingAdjustment,
        BigDecimal totalTaxLiability,
        BigDecimal tds,
        BigDecimal balance,
        BigDecimal differenceFromForm,
        List<String> notes
) {
}
