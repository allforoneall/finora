package com.mark1.tax.invoice;

import com.mark1.tax.engine.TaxProfile;
import com.mark1.tax.profile.ProfileService;
import com.mark1.tax.rules.TaxRules;
import com.mark1.tax.rules.TaxRulesCatalog;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class SavingsService {

    private final InvoiceRepository invoices;
    private final SavingsCalculator calculator;
    private final ProfileService profiles;
    private final TaxRulesCatalog rules;

    public SavingsService(InvoiceRepository invoices, SavingsCalculator calculator, ProfileService profiles, TaxRulesCatalog rules) {
        this.invoices = invoices;
        this.calculator = calculator;
        this.profiles = profiles;
        this.rules = rules;
    }

    @Transactional(readOnly = true)
    public List<InvoiceView> invoices(Long userId, String year) {
        return invoices.findByUserIdAndTaxYearOrderByInvoiceDateAscIdAsc(userId, year).stream()
                .map(InvoiceView::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public SavingsReport report(Long userId, String year) {
        ProfileService.ProfileView profile = profiles.get(userId, year);
        return calculator.report(profile.profile(),
                invoices.findByUserIdAndTaxYearOrderByInvoiceDateAscIdAsc(userId, year),
                rules.require(year));
    }

    /** What the bill would do if saved, alongside the bills already saved for the year. Nothing is stored. */
    @Transactional(readOnly = true)
    public SavingsReport.InvoiceOutcome preview(Long userId, String year, InvoiceRequest request) {
        TaxRules yearRules = rules.require(year);
        Invoice draft = new Invoice(userId, year, request);
        Optional<ProfileService.ProfileView> saved = profiles.find(userId, year);
        if (saved.isEmpty()) {
            return calculator.describe(draft, yearRules);
        }
        TaxProfile profile = saved.get().profile();
        if (request.category() == InvoiceCategory.RENT && request.rentMetro() != null) {
            profile = profile.withMetro(request.rentMetro());
        }
        List<Invoice> all = new ArrayList<>(invoices.findByUserIdAndTaxYearOrderByInvoiceDateAscIdAsc(userId, year));
        all.add(draft);
        List<SavingsReport.InvoiceOutcome> outcomes = calculator.report(profile, all, yearRules).invoices();
        return outcomes.get(outcomes.size() - 1);
    }
}
