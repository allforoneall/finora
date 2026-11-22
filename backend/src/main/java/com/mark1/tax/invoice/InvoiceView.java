package com.mark1.tax.invoice;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record InvoiceView(
        Long id,
        String year,
        InvoiceCategory category,
        String seller,
        String sellerGstin,
        String invoiceNumber,
        LocalDate invoiceDate,
        BigDecimal amount,
        BigDecimal gstAmount,
        PaymentMode paymentMode,
        boolean declaredToEmployer,
        Integer donationPercent,
        boolean donationCapped,
        String note,
        Instant createdAt,
        LocalDate loanSanctionedOn,
        boolean repairLoan,
        boolean severeDisability
) {

    static InvoiceView of(Invoice invoice) {
        return new InvoiceView(invoice.getId(), invoice.getTaxYear(), invoice.getCategory(), invoice.getSeller(),
                invoice.getSellerGstin(), invoice.getInvoiceNumber(), invoice.getInvoiceDate(), invoice.getAmount(),
                invoice.getGstAmount(), invoice.getPaymentMode(), invoice.isDeclaredToEmployer(),
                invoice.getDonationPercent(), invoice.isDonationCapped(), invoice.getNote(), invoice.getCreatedAt(),
                invoice.getLoanSanctionedOn(), invoice.isRepairLoan(), invoice.isSevereDisability());
    }
}
