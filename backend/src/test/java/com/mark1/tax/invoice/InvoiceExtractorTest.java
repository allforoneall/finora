package com.mark1.tax.invoice;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class InvoiceExtractorTest {

    private final InvoiceExtractor extractor = new InvoiceExtractor();

    @Test
    void readsAHealthInsuranceTaxInvoice() {
        InvoiceDraft draft = extractor.extractText("""
                TAX INVOICE
                Sample General Insurance Company Limited
                GSTIN: 27AAPFU0939F1ZV
                Invoice No: HI/2024/000123
                Invoice Date: 15-Jul-2024
                Health Insurance - Family Floater Policy
                Net Premium 20,000.00
                CGST @9% 1,800.00
                SGST @9% 1,800.00
                Total Premium (incl. GST) 23,600.00
                """);

        assertThat(draft.seller().value()).isEqualTo("Sample General Insurance Company Limited");
        assertThat(draft.sellerGstin().value()).isEqualTo("27AAPFU0939F1ZV");
        assertThat(draft.gstinValid()).isTrue();
        assertThat(draft.invoiceNumber().value()).isEqualTo("HI/2024/000123");
        assertThat(draft.invoiceDate().value()).isEqualTo(LocalDate.of(2024, 7, 15));
        assertThat(draft.amount().value()).isEqualByComparingTo("23600.00");
        assertThat(draft.gstAmount().value()).isEqualByComparingTo("3600.00");
        assertThat(draft.category().value()).isEqualTo(InvoiceCategory.HEALTH_INSURANCE_SELF);
    }

    @Test
    void flagsAnOrdinaryPurchaseAndABadGstin() {
        InvoiceDraft draft = extractor.extractText("""
                Tax Invoice
                Gadget Store Private Limited
                GSTIN 27AAPFU0939F1ZA
                Bill No. GS-889
                Date: 02/11/2024
                Wireless headphones 1 x 2,499.00
                IGST 18% 381.20
                Grand Total 2,499.00
                """);

        assertThat(draft.category().value()).isEqualTo(InvoiceCategory.OTHER);
        assertThat(draft.gstinValid()).isFalse();
        assertThat(draft.amount().value()).isEqualByComparingTo("2499.00");
        assertThat(draft.gstAmount().value()).isEqualByComparingTo("381.20");
        assertThat(draft.invoiceDate().value()).isEqualTo(LocalDate.of(2024, 11, 2));
        assertThat(draft.warnings()).anyMatch(warning -> warning.contains("cannot be claimed back"));
        assertThat(draft.warnings()).anyMatch(warning -> warning.contains("check digit"));
    }

    @Test
    void recognisesOtherQualifyingCategories() {
        assertThat(InvoiceExtractor.category("tuition fee receipt for term 2")).isEqualTo(InvoiceCategory.TUITION_FEES);
        assertThat(InvoiceExtractor.category("mediclaim policy for father and mother")).isEqualTo(InvoiceCategory.HEALTH_INSURANCE_PARENTS);
        assertThat(InvoiceExtractor.category("preventive health check-up package")).isEqualTo(InvoiceCategory.PREVENTIVE_CHECKUP);
        assertThat(InvoiceExtractor.category("contribution to nps tier i, pran 1100")).isEqualTo(InvoiceCategory.NPS);
        assertThat(InvoiceExtractor.category("snapshot of a laptop")).isEqualTo(InvoiceCategory.OTHER);
        assertThat(InvoiceExtractor.category("donation receipt eligible under 80g")).isEqualTo(InvoiceCategory.DONATION);
        assertThat(InvoiceExtractor.category("home loan interest certificate")).isEqualTo(InvoiceCategory.HOME_LOAN_INTEREST);
    }
}
