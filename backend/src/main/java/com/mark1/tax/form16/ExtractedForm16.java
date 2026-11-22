package com.mark1.tax.form16;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.mark1.tax.engine.TaxProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * {@code layout} names the reader that understood the PDF. {@code readStatus} is {@code COMPLETE} when every key
 * figure was found and every check passed, otherwise {@code PARTIAL}; {@code missing} lists the key figures the
 * user still has to enter. {@code formatCase} is the {@link Form16Case} the PDF was classified as.
 * {@code captions} maps each figure the label reader found to the printed caption it came from, with amounts removed.
 */
public record ExtractedForm16(
        Field<String> employerName,
        Field<String> employerTan,
        Field<String> employerPan,
        Field<String> employeeName,
        Field<String> employeePan,
        String maskedPan,
        Field<String> assessmentYear,
        Field<String> financialYear,
        Field<String> periodFrom,
        Field<String> periodTo,
        Field<String> certificateNumber,
        Field<Boolean> newRegime,
        Field<java.math.BigDecimal> salarySection17_1,
        Field<java.math.BigDecimal> perquisites,
        Field<java.math.BigDecimal> profitsInLieu,
        Field<java.math.BigDecimal> salaryFromOtherEmployers,
        Field<java.math.BigDecimal> section10Hra,
        Field<java.math.BigDecimal> section10Lta,
        Field<java.math.BigDecimal> standardDeduction,
        Field<java.math.BigDecimal> professionalTax,
        Field<java.math.BigDecimal> incomeFromSalary,
        Field<java.math.BigDecimal> houseProperty,
        Field<java.math.BigDecimal> otherSources,
        Field<java.math.BigDecimal> grossTotalIncome,
        Field<java.math.BigDecimal> section80C,
        Field<java.math.BigDecimal> section80CCC,
        Field<java.math.BigDecimal> section80CCD1,
        Field<java.math.BigDecimal> section80CCD1B,
        Field<java.math.BigDecimal> section80CCD2,
        Field<java.math.BigDecimal> section80D,
        Field<java.math.BigDecimal> section80E,
        Field<java.math.BigDecimal> section80G,
        Field<java.math.BigDecimal> section80TTA,
        Field<java.math.BigDecimal> taxableIncome,
        Field<java.math.BigDecimal> taxOnTotalIncome,
        Field<java.math.BigDecimal> rebate87A,
        Field<java.math.BigDecimal> surcharge,
        Field<java.math.BigDecimal> cess,
        Field<java.math.BigDecimal> taxPayable,
        Field<java.math.BigDecimal> tds,
        Field<java.math.BigDecimal> basicPay,
        Field<java.math.BigDecimal> hraReceived,
        Field<java.math.BigDecimal> specialAllowance,
        Field<java.math.BigDecimal> otherChapterViaDeductions,
        List<TdsQuarter> quarters,
        List<ConsistencyCheck> checks,
        List<String> warnings,
        TaxProfile suggestedProfile,
        String layout,
        String readStatus,
        List<String> missing,
        String formatCase,
        @JsonIgnore Map<String, String> captions
) {

    public static final String LAYOUT_TRACES = "TRACES";
    public static final String LAYOUT_AFCAO = "AFCAO";
    public static final String LAYOUT_GENERIC = "GENERIC";
    public static final String LAYOUT_PART_A_ONLY = "PART_A_ONLY";
    public static final String LAYOUT_LEARNED = "LEARNED";
    public static final String COMPLETE = "COMPLETE";
    public static final String PARTIAL = "PARTIAL";

    public ExtractedForm16 {
        if (formatCase == null) {
            formatCase = Form16Case.forLayout(layout);
        }
        captions = captions == null ? Map.of() : Map.copyOf(captions);
        if (missing == null) {
            List<String> absent = new ArrayList<>();
            addIfAbsent(absent, salarySection17_1, "Gross salary");
            addIfAbsent(absent, grossTotalIncome, "Gross total income");
            addIfAbsent(absent, taxableIncome, "Taxable income");
            addIfAbsent(absent, taxPayable, "Tax payable");
            addIfAbsent(absent, tds, "TDS deducted");
            missing = List.copyOf(absent);
        }
        if (readStatus == null) {
            boolean allPassed = checks == null || checks.stream().allMatch(ConsistencyCheck::passed);
            readStatus = missing.isEmpty() && allPassed ? COMPLETE : PARTIAL;
        }
    }

    private static void addIfAbsent(List<String> absent, Field<?> field, String name) {
        if (field == null || field.value() == null) {
            absent.add(name);
        }
    }
}
