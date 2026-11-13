package com.mark1.tax.form16;

import com.mark1.tax.engine.Regime;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class Form16ParserTest {

    private final Form16Parser parser = new Form16Parser();

    @Test
    void readsPartBAmountsRegimeAndAnnexure() {
        ExtractedForm16 form = parser.parseText(tracesLayout());

        assertThat(form.employeeName().value()).isEqualTo("Sample Employee");
        assertThat(form.maskedPan()).isEqualTo("ABCDE****F");
        assertThat(form.financialYear().value()).isEqualTo("fy2024-25");
        assertThat(form.newRegime().value()).isTrue();
        assertThat(form.salarySection17_1().value()).isEqualByComparingTo("219336.00");
        assertThat(form.salaryFromOtherEmployers().value()).isEqualByComparingTo("707306.00");
        assertThat(form.standardDeduction().value()).isEqualByComparingTo("75000.00");
        assertThat(form.taxableIncome().value()).isEqualByComparingTo("851642.00");
        assertThat(form.taxPayable().value()).isEqualByComparingTo("36572.00");
        assertThat(form.tds().value()).isEqualByComparingTo("5243.00");
        assertThat(form.basicPay().value()).isEqualByComparingTo("116668.00");
        assertThat(form.hraReceived().value()).isEqualByComparingTo("58334.00");
        assertThat(form.suggestedProfile().selectedRegime()).isEqualTo(Regime.NEW);
        assertThat(form.suggestedProfile().year()).isEqualTo("fy2024-25");
        assertThat(form.warnings()).anyMatch(warning -> warning.contains("another employer"));
        assertThat(form.warnings()).anyMatch(warning -> warning.contains("part of the year"));
    }

    @Test
    void consistentAmountsAreVerified() {
        ExtractedForm16 form = parser.parseText(tracesLayout());

        assertThat(form.checks()).isNotEmpty().allMatch(ConsistencyCheck::passed);
        assertThat(form.taxableIncome().confidence()).isGreaterThanOrEqualTo(0.99);
        assertThat(form.taxPayable().confidence()).isGreaterThanOrEqualTo(0.99);
    }

    @Test
    void amountsThatDoNotAddUpAreMarkedSuspect() {
        ExtractedForm16 form = parser.parseText(tracesLayout()
                .replace("12. Total taxable income (9-11) 851642.00", "12. Total taxable income (9-11) 861642.00"));

        assertThat(form.checks())
                .filteredOn(check -> !check.passed())
                .extracting(ConsistencyCheck::name)
                .containsExactly("Taxable income = gross total income - Chapter VI-A");
        assertThat(form.taxableIncome().confidence()).isLessThanOrEqualTo(0.5);
        assertThat(form.warnings()).anyMatch(warning -> warning.contains("Taxable income"));
    }

    @Test
    void rejectsTheWrongPassword() throws Exception {
        byte[] pdf = encryptedPdf("secret");

        assertThatThrownBy(() -> parser.parse(pdf, "wrong"))
                .isInstanceOf(Form16PasswordException.class);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "MARK1_FORM16", matches = ".+")
    void readsTheLocalSampleForm16() throws Exception {
        byte[] pdf = Files.readAllBytes(Path.of(System.getenv("MARK1_FORM16")));
        ExtractedForm16 form = parser.parse(pdf, System.getenv("MARK1_FORM16_PASSWORD"));

        assertThat(form.financialYear().value()).isEqualTo("fy2024-25");
        assertThat(form.newRegime().value()).isTrue();
        assertThat(form.salarySection17_1().value()).isEqualByComparingTo("219336.00");
        assertThat(form.salaryFromOtherEmployers().value()).isEqualByComparingTo("707306.00");
        assertThat(form.standardDeduction().value()).isEqualByComparingTo("75000.00");
        assertThat(form.incomeFromSalary().value()).isEqualByComparingTo("851642.00");
        assertThat(form.taxOnTotalIncome().value()).isEqualByComparingTo("35165.00");
        assertThat(form.cess().value()).isEqualByComparingTo("1407.00");
        assertThat(form.taxPayable().value()).isEqualByComparingTo("36572.00");
        assertThat(form.tds().value()).isEqualByComparingTo("5243.00");
        assertThat(form.basicPay().value()).isEqualByComparingTo("116668.00");
        assertThat(form.hraReceived().value()).isEqualByComparingTo("58334.00");
        assertThat(form.quarters()).hasSize(1);
        assertThat(form.employeePan().value()).hasSize(10);
        assertThat(form.maskedPan()).doesNotContain(form.employeePan().value().substring(5, 9));
        assertThat(form.checks()).hasSizeGreaterThanOrEqualTo(6).allMatch(ConsistencyCheck::passed);
        assertThat(form.taxPayable().confidence()).isGreaterThanOrEqualTo(0.99);
    }

    private static byte[] encryptedPdf(String password) throws Exception {
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage());
            try (PDPageContentStream stream = new PDPageContentStream(document, document.getPage(0))) {
                stream.beginText();
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                stream.newLineAtOffset(50, 700);
                stream.showText("PART B");
                stream.endText();
            }
            AccessPermission permission = new AccessPermission();
            StandardProtectionPolicy policy = new StandardProtectionPolicy("owner-password", password, permission);
            policy.setEncryptionKeyLength(128);
            document.protect(policy);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        }
    }

    private static String tracesLayout() {
        return Form16Samples.TRACES_LAYOUT;
    }
}
