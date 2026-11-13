package com.mark1.tax.invoice;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record InvoiceRequest(
        @NotNull InvoiceCategory category,
        @Size(max = 200) String seller,
        @Size(max = 15) String sellerGstin,
        @Size(max = 60) String invoiceNumber,
        LocalDate invoiceDate,
        @NotNull @DecimalMin(value = "0.01") BigDecimal amount,
        @DecimalMin(value = "0") BigDecimal gstAmount,
        PaymentMode paymentMode,
        Boolean declaredToEmployer,
        Integer donationPercent,
        Boolean donationCapped,
        @Size(max = 300) String note,
        Extracted extracted,
        /** For rent: whether the home is in a 50% HRA city. Saved to the year's profile, not to the bill. */
        Boolean rentMetro,
        /** For home-loan interest: when the loan was sanctioned (decides 80EE / 80EEA and the pre-1999 limit). */
        LocalDate loanSanctionedOn,
        /** For home-loan interest: the loan is for repairs or renovation, not buying or building. */
        Boolean repairLoan,
        /** For care of a dependant with a disability: 80% or more. */
        Boolean severeDisability
) {

    public InvoiceRequest(InvoiceCategory category, String seller, String sellerGstin, String invoiceNumber,
                          LocalDate invoiceDate, BigDecimal amount, BigDecimal gstAmount, PaymentMode paymentMode,
                          Boolean declaredToEmployer, Integer donationPercent, Boolean donationCapped, String note,
                          Extracted extracted, Boolean rentMetro) {
        this(category, seller, sellerGstin, invoiceNumber, invoiceDate, amount, gstAmount, paymentMode,
                declaredToEmployer, donationPercent, donationCapped, note, extracted, rentMetro, null, null, null);
    }

    /** What the invoice reader suggested before the user edited it. Used only for anonymous feedback. */
    public record Extracted(InvoiceCategory category, BigDecimal amount, BigDecimal gstAmount, LocalDate invoiceDate) {
    }

    @AssertTrue(message = "donationPercent must be 50 or 100 for a donation")
    public boolean isDonationPercentValid() {
        if (category != InvoiceCategory.DONATION) {
            return true;
        }
        return donationPercent != null && (donationPercent == 50 || donationPercent == 100);
    }

    @AssertTrue(message = "sellerGstin is not a valid GSTIN")
    public boolean isSellerGstinValid() {
        return sellerGstin == null || sellerGstin.isBlank() || Gstin.isValid(sellerGstin.trim().toUpperCase());
    }
}
