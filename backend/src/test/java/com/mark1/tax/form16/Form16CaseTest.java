package com.mark1.tax.form16;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class Form16CaseTest {

    private final Form16Parser plain = new Form16Parser();

    @Test
    void classifiesTheKnownLayoutsAndTheLabelReader() {
        assertThat(plain.parseText(Form16Samples.TRACES_LAYOUT).formatCase()).isEqualTo(Form16Case.CASE_1);
        assertThat(plain.parseText(Form16Samples.AFCAO_LAYOUT).formatCase()).isEqualTo(Form16Case.CASE_2);
        assertThat(plain.parseText(Form16Samples.PAYROLL_LAYOUT).formatCase()).isEqualTo(Form16Case.CASE_3);
        assertThat(plain.parseText(Form16Samples.PART_A_ONLY).formatCase()).isEqualTo(Form16Case.CASE_3);
    }

    @Test
    void theLabelReaderKeepsCaptionsWithoutAmountsOrPersonalData() {
        ExtractedForm16 form = plain.parseText(Form16Samples.PAYROLL_LAYOUT);

        assertThat(form.captions())
                .containsEntry("salary", "salary as per provisions contained in sec. 17(1)")
                .containsEntry("grossTotalIncome", "gross total income")
                .containsEntry("taxable", "total taxable income")
                .containsEntry("taxPayable", "tax payable (11+13+14-12)");
        assertThat(String.join(" ", form.captions().values()))
                .doesNotContain("abcde1234f", "sample worker", "sample traders", "12,00,000", "852600");
    }

    @Test
    void aLearnedFormatReadsAnotherCopyOfTheSameLayoutAsItsOwnCase() {
        LearnedFormat learned = new LearnedFormat(4, plain.parseText(Form16Samples.PAYROLL_LAYOUT).captions());
        Form16Parser parser = new Form16Parser(() -> List.of(learned));
        String colleague = Form16Samples.PAYROLL_LAYOUT
                .replace("Sample Worker", "Other Person").replace("ABCDE1234F", "PQRSX6789K");

        ExtractedForm16 form = parser.parseText(colleague);

        assertThat(form.formatCase()).isEqualTo("CASE_4");
        assertThat(form.layout()).isEqualTo(ExtractedForm16.LAYOUT_LEARNED);
        assertThat(form.readStatus()).isEqualTo(ExtractedForm16.COMPLETE);
        assertThat(form.salarySection17_1().value()).isEqualByComparingTo("1200000");
        assertThat(form.taxableIncome().value()).isEqualByComparingTo("852600");
        assertThat(form.tds().value()).isEqualByComparingTo("86340.80");
        assertThat(form.warnings()).noneMatch(warning -> warning.contains("matching the printed labels"));
    }

    @Test
    void aLearnedFormatIsUsedOnlyWhenEveryCaptionIsPrinted() {
        LearnedFormat learned = new LearnedFormat(4, plain.parseText(Form16Samples.PAYROLL_LAYOUT).captions());
        Form16Parser parser = new Form16Parser(() -> List.of(learned));

        assertThat(parser.parseText(Form16Samples.TRACES_LAYOUT).formatCase()).isEqualTo(Form16Case.CASE_1);
        String otherSoftware = Form16Samples.PAYROLL_LAYOUT.replace("7. Gross total income", "7. Gross Total Income (5+6)");
        assertThat(parser.parseText(otherSoftware).formatCase()).isEqualTo(Form16Case.CASE_3);
    }

    @Test
    void aLearnedCaptionReadsAFigureTheGeneralLabelsWouldOnlyWorkOut() {
        String layout = Form16Samples.PAYROLL_LAYOUT.replace("10. Total taxable income ", "10. Net income chargeable to tax");
        ExtractedForm16 first = plain.parseText(layout);
        assertThat(first.taxableIncome().confidence()).isEqualTo(0.75);
        LearnedFormat learned = new LearnedFormat(5, java.util.Map.of(
                "salary", first.captions().get("salary"),
                "grossTotalIncome", "gross total income",
                "taxable", "net income chargeable to tax",
                "taxPayable", first.captions().get("taxPayable")));

        ExtractedForm16 form = new Form16Parser(() -> List.of(learned)).parseText(layout);

        assertThat(form.formatCase()).isEqualTo("CASE_5");
        assertThat(form.taxableIncome().value()).isEqualByComparingTo("852600");
        assertThat(form.taxableIncome().confidence()).isGreaterThanOrEqualTo(0.99);
    }

    @Test
    void readsForm130UnderTheIncomeTaxAct2025() {
        ExtractedForm16 form = plain.parseText(Form16Samples.FORM_130);

        assertThat(form.formatCase()).isEqualTo(Form16Case.CASE_3);
        assertThat(form.financialYear().value()).isEqualTo("ty2026-27");
        assertThat(form.salarySection17_1().value()).isEqualByComparingTo("1500000");
        assertThat(form.standardDeduction().value()).isEqualByComparingTo("75000");
        assertThat(form.taxableIncome().value()).isEqualByComparingTo("1425000");
        assertThat(form.taxPayable().value()).isEqualByComparingTo("97500");
        assertThat(form.tds().value()).isEqualByComparingTo("97500");
        assertThat(form.newRegime().value()).isTrue();
        assertThat(form.warnings()).anyMatch(warning -> warning.contains("Form 130"));
    }
}
