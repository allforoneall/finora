package com.mark1.tax.filing;

import com.mark1.tax.engine.Disability;
import com.mark1.tax.engine.Money;
import com.mark1.tax.engine.ReturnFacts;
import com.mark1.tax.engine.TaxCalculator;
import com.mark1.tax.engine.TaxComparison;
import com.mark1.tax.engine.TaxProfile;
import com.mark1.tax.engine.TaxResult;
import com.mark1.tax.rules.TaxRules;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Picks the ITR form for an individual, following the e-filing portal's "Returns and forms applicable" rules. */
@Component
public class ItrAdvisor {

    static final BigDecimal INCOME_LIMIT = Money.rupees(5000000);
    static final BigDecimal LTCG_112A_LIMIT = Money.rupees(125000);
    static final BigDecimal AGRICULTURAL_LIMIT = Money.rupees(5000);

    private final TaxCalculator calculator;

    public ItrAdvisor(TaxCalculator calculator) {
        this.calculator = calculator;
    }

    public record Suggestion(String year, String form, String name, String summary, List<String> why,
                             List<String> notSimpler, List<String> unanswered, List<String> documents) {
    }

    public Suggestion suggest(TaxProfile profile, TaxRules rules) {
        ReturnFacts f = profile.returnFacts();
        TaxComparison comparison = calculator.compare(profile, rules);
        TaxResult chosen = comparison.selectedRegime() == comparison.oldRegime().regime()
                ? comparison.oldRegime() : comparison.newRegime();
        BigDecimal totalIncome = chosen.taxableIncome();
        BigDecimal ltcg = Money.nz(f.longTermGains112A());
        int houses = f.houseProperties() != null ? f.houseProperties()
                : profile.income().houseProperty().signum() != 0 ? 1 : 0;

        // Reasons ITR-1 and ITR-4 are both ruled out; the page lists the same exclusions for both.
        List<String> blockers = new ArrayList<>();
        if (!profile.residentTaxpayer()) {
            blockers.add("You are not resident in India this year.");
        }
        if (totalIncome.compareTo(INCOME_LIMIT) > 0) {
            blockers.add("Your total income is above " + Money.format(INCOME_LIMIT) + ".");
        }
        if (yes(f.companyDirector())) {
            blockers.add("You are a director in a company.");
        }
        if (yes(f.shortTermCapitalGains())) {
            blockers.add("You have short-term capital gains.");
        }
        if (ltcg.compareTo(LTCG_112A_LIMIT) > 0) {
            blockers.add("Your long-term gains on listed shares or equity funds are above " + Money.format(LTCG_112A_LIMIT) + ".");
        }
        if (yes(f.otherCapitalGains())) {
            blockers.add("You have capital gains on property, gold, debt funds or other assets.");
        }
        if (yes(f.unlistedShares())) {
            blockers.add("You held unlisted equity shares during the year.");
        }
        if (yes(f.foreignAssetsOrIncome())) {
            blockers.add("You have assets, a signing authority or income outside India.");
        }
        if (yes(f.esopTaxDeferred())) {
            blockers.add("Tax on your start-up ESOPs is deferred.");
        }
        if (yes(f.carriedForwardLosses())) {
            blockers.add("You have losses brought forward or to carry forward.");
        }
        if (houses > 1) {
            blockers.add("You have more than one house property.");
        }
        if (Money.nz(f.agriculturalIncome()).compareTo(AGRICULTURAL_LIMIT) > 0) {
            blockers.add("Your agricultural income is above " + Money.format(AGRICULTURAL_LIMIT) + ".");
        }
        List<String> itr1Only = new ArrayList<>();
        if (yes(f.cashWithdrawalTds())) {
            itr1Only.add("Tax was deducted on your cash withdrawals (section 194N).");
        }

        ReturnFacts.BusinessIncome business = f.business();
        String form;
        List<String> why = new ArrayList<>();
        List<String> notSimpler = new ArrayList<>(blockers);
        if (business == ReturnFacts.BusinessIncome.NONE && blockers.isEmpty() && itr1Only.isEmpty()) {
            form = "ITR-1";
            why.add("Your income is from salary or pension, " + (houses == 1 ? "one house property" : "no house property")
                    + " and other sources such as interest, and is up to " + Money.format(INCOME_LIMIT) + ".");
            if (ltcg.signum() > 0) {
                why.add("Long-term gains on listed shares up to " + Money.format(LTCG_112A_LIMIT) + " can be shown in ITR-1.");
            }
        } else if (business == ReturnFacts.BusinessIncome.PRESUMPTIVE && blockers.isEmpty()) {
            form = "ITR-4";
            why.add("You declare business or professional income on a presumptive basis (sections 44AD, 44ADA or 44AE) and meet the ITR-4 limits.");
            why.add("ITR-4 is optional: you can file ITR-3 instead if you keep full accounts.");
        } else if (business != ReturnFacts.BusinessIncome.NONE) {
            form = "ITR-3";
            why.add(business == ReturnFacts.BusinessIncome.REGULAR
                    ? "You have business or professional income that isn't presumptive."
                    : "You have presumptive business income, but something below rules out ITR-4.");
        } else {
            form = "ITR-2";
            why.add("You have no business income, but something below rules out ITR-1.");
            notSimpler.addAll(itr1Only);
        }

        return new Suggestion(rules.id(), form, name(form), summary(form), List.copyOf(why), List.copyOf(notSimpler),
                unanswered(f), documents(profile, chosen, rules));
    }

    private static String name(String form) {
        return switch (form) {
            case "ITR-1" -> "Sahaj";
            case "ITR-4" -> "Sugam";
            default -> "";
        };
    }

    private static String summary(String form) {
        return switch (form) {
            case "ITR-1" -> "The simplest return, for residents with salary, one house and interest income up to ₹50 lakh.";
            case "ITR-2" -> "For individuals without business income who can't use ITR-1, for example with capital gains or foreign assets.";
            case "ITR-3" -> "For individuals with business or professional income, along with any other income.";
            case "ITR-4" -> "For residents with presumptive business or professional income up to ₹50 lakh in total.";
            default -> "";
        };
    }

    private static List<String> unanswered(ReturnFacts f) {
        List<String> missing = new ArrayList<>();
        if (f.companyDirector() == null) missing.add("companyDirector");
        if (f.unlistedShares() == null) missing.add("unlistedShares");
        if (f.foreignAssetsOrIncome() == null) missing.add("foreignAssetsOrIncome");
        if (f.shortTermCapitalGains() == null) missing.add("shortTermCapitalGains");
        if (f.otherCapitalGains() == null) missing.add("otherCapitalGains");
        if (f.businessIncome() == null) missing.add("businessIncome");
        if (f.carriedForwardLosses() == null) missing.add("carriedForwardLosses");
        return List.copyOf(missing);
    }

    private static List<String> documents(TaxProfile profile, TaxResult chosen, TaxRules rules) {
        List<String> documents = new ArrayList<>();
        documents.add("Form 16 from each employer.");
        documents.add("Form 26AS and the Annual Information Statement (AIS) from the e-filing portal, to match TDS and interest.");
        if (chosen.rentWithoutHra().signum() > 0) {
            documents.add("Form 10BA, filed on the portal before the return, for the rent deduction under section "
                    + rules.label("rentWithoutHra") + ".");
        }
        if (profile.disability() != Disability.NONE) {
            documents.add("Your disability certificate, and Form 10-IA for autism, cerebral palsy or multiple disabilities.");
        }
        if (yes(profile.returnFacts().foreignAssetsOrIncome())) {
            documents.add("Form 67 before the return, if you claim credit for tax paid abroad.");
        }
        documents.add("Form 10E before the return, only if your salary includes arrears or an advance and you claim relief under section "
                + rules.label("arrearsRelief") + ".");
        return List.copyOf(documents);
    }

    private static boolean yes(Boolean value) {
        return Boolean.TRUE.equals(value);
    }
}
