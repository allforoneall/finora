package com.mark1.tax.invoice;

import com.mark1.tax.advisor.Recommendation;
import com.mark1.tax.engine.Regime;
import com.mark1.tax.engine.TaxComparison;
import com.mark1.tax.engine.TaxProfile;

import java.math.BigDecimal;
import java.util.List;

public record SavingsReport(
        String year,
        TaxComparison withoutInvoices,
        TaxComparison withInvoices,
        BigDecimal bestTaxWithoutInvoices,
        BigDecimal bestTaxWithInvoices,
        BigDecimal totalSaving,
        Regime recommendedRegime,
        List<SectionSummary> sections,
        List<InvoiceOutcome> invoices,
        List<Recommendation> recommendations,
        List<String> notes,
        TaxProfile adjustedProfile
) {

    public record SectionSummary(
            String key,
            String section,
            String title,
            BigDecimal fromForm16,
            BigDecimal fromInvoices,
            BigDecimal limit,
            BigDecimal counted,
            BigDecimal headroom
    ) {
    }

    /**
     * What one bill does for the user's tax. The rupee figures are leave-one-out: tax with every bill minus tax
     * without this one, so a bill that lands after a section limit is used up shows zero. They are null when there
     * is no tax profile for the year to compare against.
     */
    public record InvoiceOutcome(
            Long id,
            InvoiceCategory category,
            String seller,
            BigDecimal amount,
            boolean counted,
            String reason,
            String section,
            List<Regime> regimes,
            BigDecimal deduction,
            BigDecimal oldRegimeSaving,
            BigDecimal newRegimeSaving,
            BigDecimal taxSaving,
            String headline,
            List<String> details
    ) {
    }
}
