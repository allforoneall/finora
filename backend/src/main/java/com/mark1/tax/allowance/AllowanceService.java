package com.mark1.tax.allowance;

import com.mark1.tax.engine.AllowanceCalculator;
import com.mark1.tax.engine.Allowances;
import com.mark1.tax.engine.Money;
import com.mark1.tax.engine.Regime;
import com.mark1.tax.engine.TaxComparison;
import com.mark1.tax.engine.TaxProfile;
import com.mark1.tax.invoice.Invoice;
import com.mark1.tax.invoice.InvoiceRepository;
import com.mark1.tax.invoice.SavingsCalculator;
import com.mark1.tax.profile.ProfileService;
import com.mark1.tax.rules.TaxRules;
import com.mark1.tax.rules.TaxRulesCatalog;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Service
public class AllowanceService {

    private final ProfileService profiles;
    private final InvoiceRepository invoices;
    private final SavingsCalculator savings;
    private final TaxRulesCatalog rules;

    public AllowanceService(ProfileService profiles, InvoiceRepository invoices, SavingsCalculator savings, TaxRulesCatalog rules) {
        this.profiles = profiles;
        this.invoices = invoices;
        this.savings = savings;
        this.rules = rules;
    }

    /**
     * @param exemptOld   old-regime exempt amount from the allowance details alone, leave travel included
     * @param taxWithout  tax with the year's bills but without the allowance details, by regime
     */
    public record Report(String year, Allowances allowances, List<AllowanceCalculator.Line> lines,
                         BigDecimal received, BigDecimal exemptOld, BigDecimal exemptNew,
                         RegimeTax oldRegime, RegimeTax newRegime, Regime recommendedRegime,
                         BigDecimal taxPayable, BigDecimal saving, List<String> notes) {
    }

    public record RegimeTax(Regime regime, BigDecimal taxWithout, BigDecimal taxWith, BigDecimal saving) {
    }

    @Transactional(readOnly = true)
    public Report report(Long userId, String year) {
        return report(userId, year, profiles.get(userId, year).profile());
    }

    @Transactional
    public Report save(Long userId, String year, Allowances allowances) {
        return report(userId, year, profiles.setAllowances(userId, year, allowances).profile());
    }

    private Report report(Long userId, String year, TaxProfile profile) {
        TaxRules yearRules = rules.require(year);
        List<Invoice> bills = invoices.findByUserIdAndTaxYearOrderByInvoiceDateAscIdAsc(userId, year);
        TaxComparison without = savings.report(profile.withAllowances(Allowances.none()), bills, yearRules).withInvoices();
        TaxComparison with = savings.report(profile, bills, yearRules).withInvoices();
        AllowanceCalculator.Result result = AllowanceCalculator.calculate(profile, yearRules);

        RegimeTax old = regime(Regime.OLD, without.oldRegime().totalTaxLiability(), with.oldRegime().totalTaxLiability());
        RegimeTax neu = regime(Regime.NEW, without.newRegime().totalTaxLiability(), with.newRegime().totalTaxLiability());
        BigDecimal bestWithout = without.oldRegime().totalTaxLiability().min(without.newRegime().totalTaxLiability());
        BigDecimal bestWith = with.oldRegime().totalTaxLiability().min(with.newRegime().totalTaxLiability());

        return new Report(year, profile.allowances(), result.lines(), result.received(),
                result.oldRegime().add(result.leaveTravel()), result.newRegime(), old, neu, with.recommendedRegime(),
                bestWith, bestWithout.subtract(bestWith), notes(profile, result, yearRules));
    }

    private static RegimeTax regime(Regime regime, BigDecimal without, BigDecimal with) {
        return new RegimeTax(regime, without, with, without.subtract(with));
    }

    private static List<String> notes(TaxProfile profile, AllowanceCalculator.Result result, TaxRules rules) {
        List<String> notes = new ArrayList<>();
        notes.add("Enter only allowances that are already part of your gross salary in Form 16. The exempt part then comes off that salary.");
        notes.add("The new regime keeps only travel on tour or transfer, daily allowance on tour, official conveyance, the disabled employee's transport allowance, and the meal and gift limits.");
        if (profile.income().otherExemptions().signum() > 0 && result.oldRegime().signum() > 0) {
            notes.add("Your Form 16 already lists " + Money.format(profile.income().otherExemptions())
                    + " of other exemptions. The larger of that and these details is used, so nothing is counted twice.");
        }
        if (profile.income().ltaExemption().signum() > 0 && result.leaveTravel().signum() > 0) {
            notes.add("Your Form 16 already exempts " + Money.format(profile.income().ltaExemption())
                    + " of leave travel. The larger of that and your figure is used.");
        }
        if (!rules.act1961()) {
            notes.add("From tax year 2026-27, the Income-tax Rules 2026 raise these limits, for example children education to "
                    + Money.format(rules.allowances().childEducationMonthly()) + " and hostel to "
                    + Money.format(rules.allowances().childHostelMonthly()) + " a month per child, and meals to "
                    + Money.format(rules.allowances().mealPerMeal()) + " each.");
        }
        notes.add("Keep the bills or your employer's records for anything exempt up to what you spent, such as uniform, conveyance or travel.");
        return List.copyOf(notes);
    }
}
