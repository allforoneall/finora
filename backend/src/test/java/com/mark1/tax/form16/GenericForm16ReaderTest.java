package com.mark1.tax.form16;

import com.mark1.tax.engine.Regime;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GenericForm16ReaderTest {

    private final Form16Parser parser = new Form16Parser();

    @Test
    void readsAnUnknownPayrollLayoutByItsLabels() {
        ExtractedForm16 form = parser.parseText(Form16Samples.PAYROLL_LAYOUT);

        assertThat(form.layout()).isEqualTo(ExtractedForm16.LAYOUT_GENERIC);
        assertThat(form.readStatus()).isEqualTo(ExtractedForm16.COMPLETE);
        assertThat(form.missing()).isEmpty();
        assertThat(form.financialYear().value()).isEqualTo("fy2025-26");
        assertThat(form.employerName().value()).isEqualTo("Sample Traders LLP");
        assertThat(form.employeeName().value()).isEqualTo("Sample Worker");
        assertThat(form.maskedPan()).isEqualTo("ABCDE****F");
        assertThat(form.salarySection17_1().value()).isEqualByComparingTo("1200000");
        assertThat(form.section10Hra().value()).isEqualByComparingTo("120000");
        assertThat(form.standardDeduction().value()).isEqualByComparingTo("50000");
        assertThat(form.professionalTax().value()).isEqualByComparingTo("2400");
        assertThat(form.incomeFromSalary().value()).isEqualByComparingTo("1027600");
        assertThat(form.section80C().value()).isEqualByComparingTo("150000");
        assertThat(form.section80D().value()).isEqualByComparingTo("25000");
        assertThat(form.taxableIncome().value()).isEqualByComparingTo("852600");
        assertThat(form.cess().value()).isEqualByComparingTo("3320.80");
        assertThat(form.taxPayable().value()).isEqualByComparingTo("86340.80");
        assertThat(form.tds().value()).isEqualByComparingTo("86340.80");
        assertThat(form.checks()).hasSizeGreaterThanOrEqualTo(7).allMatch(ConsistencyCheck::passed);
        assertThat(form.taxableIncome().confidence()).isGreaterThanOrEqualTo(0.99);
    }

    @Test
    void infersTheOldRegimeFromDeductionsOnlyItAllows() {
        ExtractedForm16 form = parser.parseText(Form16Samples.PAYROLL_LAYOUT);

        assertThat(form.newRegime().value()).isFalse();
        assertThat(form.newRegime().confidence()).isEqualTo(0.75);
        assertThat(form.suggestedProfile().selectedRegime()).isEqualTo(Regime.OLD);
        assertThat(form.warnings()).anyMatch(warning -> warning.contains("old regime is assumed"));
        assertThat(form.warnings()).anyMatch(warning -> warning.contains("Form 26AS"));
    }

    @Test
    void worksOutTotalsThatAreNotPrinted() {
        ExtractedForm16 form = parser.parseText(Form16Samples.PAYROLL_LAYOUT
                .replaceAll("(?m)^.*Gross total income.*\\R", "")
                .replaceAll("(?m)^.*Total taxable income.*\\R", ""));

        assertThat(form.grossTotalIncome().value()).isEqualByComparingTo("1027600");
        assertThat(form.taxableIncome().value()).isEqualByComparingTo("852600");
        assertThat(form.taxableIncome().confidence()).isEqualTo(0.75);
        assertThat(form.warnings()).anyMatch(warning -> warning.contains("worked out") && warning.contains("taxable income"));
    }

    @Test
    void figuresThatDoNotAddUpAreFlagged() {
        ExtractedForm16 form = parser.parseText(Form16Samples.PAYROLL_LAYOUT.replace("Rs. 8,52,600.00", "Rs. 8,62,600.00"));

        assertThat(form.readStatus()).isEqualTo(ExtractedForm16.PARTIAL);
        assertThat(form.taxableIncome().confidence()).isLessThanOrEqualTo(0.5);
        assertThat(form.warnings()).anyMatch(warning -> warning.startsWith("Check failed: Taxable income"));
    }

    @Test
    void partAOnlyKeepsTheTdsAndListsWhatIsMissing() {
        ExtractedForm16 form = parser.parseText(Form16Samples.PART_A_ONLY);

        assertThat(form.layout()).isEqualTo(ExtractedForm16.LAYOUT_PART_A_ONLY);
        assertThat(form.readStatus()).isEqualTo(ExtractedForm16.PARTIAL);
        assertThat(form.tds().value()).isEqualByComparingTo("86340.80");
        assertThat(form.quarters()).hasSize(4);
        assertThat(form.salarySection17_1().value()).isNull();
        assertThat(form.missing()).contains("Gross salary", "Taxable income").doesNotContain("TDS deducted");
        assertThat(form.financialYear().value()).isEqualTo("fy2025-26");
        assertThat(form.warnings()).anyMatch(warning -> warning.contains("only Part A"));
    }

    @Test
    void knownLayoutsSayWhichReaderWasUsed() {
        assertThat(parser.parseText(Form16Samples.TRACES_LAYOUT).layout()).isEqualTo(ExtractedForm16.LAYOUT_TRACES);
        assertThat(parser.parseText(Form16Samples.TRACES_LAYOUT).readStatus()).isEqualTo(ExtractedForm16.COMPLETE);
        assertThat(parser.parseText(Form16Samples.AFCAO_LAYOUT).layout()).isEqualTo(ExtractedForm16.LAYOUT_AFCAO);
    }

    @Test
    void tracesWithoutTheRegimeQuestionInfersTheRegime() {
        ExtractedForm16 form = parser.parseText(Form16Samples.TRACES_LAYOUT
                .replace("Whether opting out of taxation u/s 115BAC(1A)? No\n", "")
                .replace("section 10(13A) 0.00", "section 10(13A) 50000.00"));

        assertThat(form.newRegime().value()).isFalse();
        assertThat(form.warnings()).anyMatch(warning -> warning.contains("old regime is assumed"));
    }

    @Test
    void otherDocumentsGetAdviceInsteadOfAParseError() {
        assertThatThrownBy(() -> parser.parseText("Annual Tax Statement\nForm 26AS\nPART-I Details of Tax Deducted at Source\nSection 192 1,00,000.00"))
                .isInstanceOf(Form16ParseException.class).hasMessageContaining("Form 26AS");
        assertThatThrownBy(() -> parser.parseText("FORM NO. 16A\nCertificate under section 203 for tax deducted at source on interest\nAmount 12,000.00"))
                .isInstanceOf(Form16ParseException.class).hasMessageContaining("income other than salary");
        assertThatThrownBy(() -> parser.parseText("Annual Information Statement (AIS)\nPart A General Information\nTDS/TCS Information"))
                .isInstanceOf(Form16ParseException.class).hasMessageContaining("Annual Information Statement");
        assertThatThrownBy(() -> parser.parseText("Payslip for the month of June 2025\nBasic 50,000 HRA 20,000\nNet Pay 65,000"))
                .isInstanceOf(Form16ParseException.class).hasMessageContaining("payslip");
        assertThatThrownBy(() -> parser.parseText("FORM NO. 130\nCertificate for tax deducted at source on salary\nTax Year 2026-27"))
                .isInstanceOf(Form16ParseException.class).hasMessageContaining("Income-tax Act, 2025")
                .hasMessageContaining("none of its salary or tax figures");
        assertThatThrownBy(() -> parser.parseText("Electricity bill for October, amount due 2,450.00, pay by 15 November"))
                .isInstanceOf(Form16ParseException.class).hasMessageContaining("does not look like a Form 16");
    }

    @Test
    void scansAndUnreadableForm16sSayWhatToDo() {
        assertThatThrownBy(() -> parser.parseText("  1  \n 2 "))
                .isInstanceOf(Form16ParseException.class).hasMessageContaining("scan");
        assertThatThrownBy(() -> parser.parseText("Form 16\nThis certificate is issued by the employer for the year.\nSigned"))
                .isInstanceOf(Form16ParseException.class).hasMessageContaining("none of its salary or tax figures");
    }

    @Test
    void amountsAreNotConfusedWithSectionNumbersOrFormulas() {
        assertThat(GenericForm16Reader.lastAmount(" under section 16(ia) Rs. 75,000.00", false)).isEqualByComparingTo("75000");
        assertThat(GenericForm16Reader.lastAmount(" (13+15+16-14) 36572.00", false)).isEqualByComparingTo("36572");
        assertThat(GenericForm16Reader.lastAmount(" @ 4% 1,407", false)).isEqualByComparingTo("1407");
        assertThat(GenericForm16Reader.lastAmount(" for 2025-26", false)).isNull();
        assertThat(GenericForm16Reader.lastAmount(" reported -2,00,000.00", true)).isEqualByComparingTo("-200000");
    }
}
