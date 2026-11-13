package com.mark1.tax.form16;

import com.mark1.tax.engine.AgeGroup;
import com.mark1.tax.engine.Regime;
import com.mark1.tax.engine.TaxCalculator;
import com.mark1.tax.engine.TaxComparison;
import com.mark1.tax.rules.TaxRulesCatalog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class AfcaoForm16ReaderTest {

    private final Form16Parser parser = new Form16Parser();

    @Test
    void readsTheAirForceLayout() {
        ExtractedForm16 form = parser.parseText(Form16Samples.AFCAO_LAYOUT);

        assertThat(form.employerName().value()).isEqualTo("INDIAN AIR FORCE");
        assertThat(form.employerTan().value()).isEqualTo("DELA12345B");
        assertThat(form.employeeName().value()).isEqualTo("SAMPLE AIRMAN");
        assertThat(form.maskedPan()).isEqualTo("ABCDE****F");
        assertThat(form.financialYear().value()).isEqualTo("fy2023-24");
        assertThat(form.assessmentYear().value()).isEqualTo("2024-25");
        assertThat(form.newRegime().value()).isTrue();
        assertThat(form.salarySection17_1().value()).isEqualByComparingTo("1150000");
        assertThat(form.standardDeduction().value()).isEqualByComparingTo("50000");
        assertThat(form.incomeFromSalary().value()).isEqualByComparingTo("1100000");
        assertThat(form.otherSources().value()).isEqualByComparingTo("1000");
        assertThat(form.grossTotalIncome().value()).isEqualByComparingTo("1101000");
        assertThat(form.section80C().value()).isEqualByComparingTo("0");
        assertThat(form.taxableIncome().value()).isEqualByComparingTo("1101000");
        assertThat(form.cess().value()).isEqualByComparingTo("3006");
        assertThat(form.taxPayable().value()).isEqualByComparingTo("78156");
        assertThat(form.tds().value()).isEqualByComparingTo("78156");
        assertThat(form.quarters()).hasSize(4);
        assertThat(form.basicPay().value()).isEqualByComparingTo("600000");
        assertThat(form.hraReceived().value()).isEqualByComparingTo("180000");
        assertThat(form.certificateNumber().value()).isEqualTo("202324900001");

        assertThat(form.checks()).hasSize(10).allMatch(ConsistencyCheck::passed);
        assertThat(form.taxPayable().confidence()).isGreaterThanOrEqualTo(0.99);
        assertThat(form.warnings())
                .anyMatch(warning -> warning.contains("₹20,000") && warning.contains("not included in the exemption total"))
                .anyMatch(warning -> warning.contains("Section 80C payments of ₹2,00,000"))
                .anyMatch(warning -> warning.contains("provident fund"))
                .noneMatch(warning -> warning.startsWith("Check failed"));
    }

    @Test
    void suggestedProfileReproducesTheTaxOnTheCertificate() {
        ExtractedForm16 form = parser.parseText(Form16Samples.AFCAO_LAYOUT);
        var profile = form.suggestedProfile();

        assertThat(profile.year()).isEqualTo("fy2023-24");
        assertThat(profile.ageGroup()).isEqualTo(AgeGroup.BELOW_60);
        assertThat(profile.selectedRegime()).isEqualTo(Regime.NEW);
        assertThat(profile.income().basicPlusDa()).isEqualByComparingTo("900000");
        assertThat(profile.income().otherIncome()).isEqualByComparingTo("1000");
        assertThat(profile.deductions().section80C()).isEqualByComparingTo("200000");

        TaxComparison comparison = new TaxCalculator().compare(profile, new TaxRulesCatalog().require("fy2023-24"));
        assertThat(comparison.newRegime().totalTaxLiability()).isEqualByComparingTo("78160");
    }

    @Test
    void dateOfBirthSetsTheAgeGroup() {
        ExtractedForm16 form = parser.parseText(Form16Samples.AFCAO_LAYOUT.replace("DOB 15-AUG-85", "DOB 01-FEB-62"));

        assertThat(form.suggestedProfile().ageGroup()).isEqualTo(AgeGroup.SENIOR);
        assertThat(form.suggestedProfile().deductions().selfSenior()).isTrue();
    }

    @Test
    void amountsThatDoNotAddUpAreMarkedSuspect() {
        ExtractedForm16 form = parser.parseText(Form16Samples.AFCAO_LAYOUT
                .replace("12. Total Income(9-11)  1101000", "12. Total Income(9-11)  1111000"));

        assertThat(form.checks()).filteredOn(check -> !check.passed())
                .extracting(ConsistencyCheck::name)
                .containsExactly("Taxable income = gross total income - Chapter VI-A");
        assertThat(form.taxableIncome().confidence()).isLessThanOrEqualTo(0.5);
    }

    @Test
    void readsTheLayoutFromAPasswordProtectedPdf() throws Exception {
        ExtractedForm16 form = parser.parse(Form16Samples.pdf(Form16Samples.AFCAO_LAYOUT, "secret"), "secret");

        assertThat(form.financialYear().value()).isEqualTo("fy2023-24");
        assertThat(form.taxableIncome().value()).isEqualByComparingTo("1101000");
        assertThat(form.checks()).allMatch(ConsistencyCheck::passed);
    }

    @Test
    void readsAsteriskPaddedAmounts() {
        assertThat(AfcaoForm16Reader.amounts("(f) Section 80CCD(2) ******0 ***1373 *673900"))
                .containsExactly(BigDecimal.ZERO, new BigDecimal("1373"), new BigDecimal("673900"));
        assertThat(AfcaoForm16Reader.amounts("19. Relief under Sec 89  ******0")).last().isEqualTo(BigDecimal.ZERO);
        assertThat(AfcaoForm16Reader.amounts("4. Less: Standard deduction u/s 16 (ia)")).isEmpty();
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "MARK1_AFCAO_FORM16", matches = ".+")
    void readsALocalAirForceForm16() throws Exception {
        byte[] pdf = Files.readAllBytes(Path.of(System.getenv("MARK1_AFCAO_FORM16")));
        ExtractedForm16 form = parser.parse(pdf, System.getenv("MARK1_AFCAO_FORM16_PASSWORD"));

        assertThat(form.employerName().value()).isEqualTo("INDIAN AIR FORCE");
        assertThat(form.employeePan().value()).hasSize(10);
        assertThat(form.salarySection17_1().value()).isPositive();
        assertThat(form.taxPayable().value()).isNotNull();
        assertThat(form.quarters()).isNotEmpty();
        assertThat(form.checks()).hasSizeGreaterThanOrEqualTo(9).allMatch(ConsistencyCheck::passed);
    }
}
