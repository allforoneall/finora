package com.mark1.tax.invoice;

import com.mark1.tax.form16.Field;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record InvoiceDraft(
        Field<String> seller,
        Field<String> sellerGstin,
        boolean gstinValid,
        Field<String> invoiceNumber,
        Field<LocalDate> invoiceDate,
        Field<BigDecimal> amount,
        Field<BigDecimal> gstAmount,
        Field<InvoiceCategory> category,
        List<String> warnings
) {
}
