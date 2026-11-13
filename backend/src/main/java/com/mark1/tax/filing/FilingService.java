package com.mark1.tax.filing;

import com.mark1.tax.engine.Regime;
import com.mark1.tax.engine.ReturnFacts;
import com.mark1.tax.engine.TaxCalculator;
import com.mark1.tax.engine.TaxComparison;
import com.mark1.tax.engine.TaxProfile;
import com.mark1.tax.profile.ProfileService;
import com.mark1.tax.rules.TaxRules;
import com.mark1.tax.rules.TaxRulesCatalog;
import com.mark1.tax.rules.UnknownTaxYearException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class FilingService {

    private final ProfileService profiles;
    private final TaxRulesCatalog catalog;
    private final TaxCalculator calculator;
    private final ItrAdvisor advisor;
    private final ArrearsRelief arrears;

    public FilingService(ProfileService profiles, TaxRulesCatalog catalog, TaxCalculator calculator, ItrAdvisor advisor,
                         ArrearsRelief arrears) {
        this.profiles = profiles;
        this.catalog = catalog;
        this.calculator = calculator;
        this.advisor = advisor;
        this.arrears = arrears;
    }

    public ItrAdvisor.Suggestion itrForm(Long userId, String year) {
        TaxRules rules = catalog.require(year);
        return advisor.suggest(profiles.get(userId, year).profile(), rules);
    }

    public ItrAdvisor.Suggestion saveReturnFacts(Long userId, String year, ReturnFacts facts) {
        TaxRules rules = catalog.require(year);
        return advisor.suggest(profiles.setReturnFacts(userId, year, facts).profile(), rules);
    }

    public ArrearsRelief.Result arrearsRelief(Long userId, String year, ArrearsRelief.Request request) {
        TaxRules rules = catalog.require(year);
        TaxProfile current = profiles.get(userId, year).profile();
        int currentStart = startYear(year);
        List<ArrearsRelief.Resolved> resolved = new ArrayList<>();
        for (ArrearsRelief.Entry entry : request.entries()) {
            TaxRules earlier;
            try {
                earlier = catalog.require(entry.year());
            } catch (UnknownTaxYearException exception) {
                throw new FilingInputException("Finora has tax rates from FY 2023-24 onwards. For arrears of " + entry.year()
                        + ", work out Form 10E on the e-filing portal with that year's figures.");
            }
            if (startYear(entry.year()) >= currentStart) {
                throw new FilingInputException("Arrears must belong to a year before " + rules.displayName() + ".");
            }
            Optional<TaxProfile> saved = profiles.find(userId, entry.year()).map(ProfileService.ProfileView::profile);
            Regime regime = entry.regime() != null ? entry.regime()
                    : saved.map(p -> p.selectedRegime() != null ? p.selectedRegime() : calculator.compare(p, earlier).recommendedRegime())
                    .orElse(null);
            BigDecimal taxable = entry.taxableIncome();
            if (taxable == null && saved.isPresent() && regime != null) {
                TaxComparison comparison = calculator.compare(saved.get(), earlier);
                taxable = (regime == Regime.OLD ? comparison.oldRegime() : comparison.newRegime()).taxableIncome();
            }
            if (taxable == null || regime == null) {
                throw new FilingInputException("Enter the taxable income and regime for " + earlier.displayName()
                        + ", or upload that year's Form 16 first.");
            }
            resolved.add(new ArrearsRelief.Resolved(entry, earlier, taxable, regime));
        }
        return arrears.calculate(current, rules, resolved);
    }

    private static int startYear(String id) {
        String digits = id.replaceAll("\\D", "");
        return digits.length() >= 4 ? Integer.parseInt(digits.substring(0, 4)) : 0;
    }

    public static class FilingInputException extends RuntimeException {
        public FilingInputException(String message) {
            super(message);
        }
    }
}
