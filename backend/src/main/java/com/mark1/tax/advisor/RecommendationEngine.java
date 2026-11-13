package com.mark1.tax.advisor;

import com.mark1.tax.engine.Deductions;
import com.mark1.tax.engine.Money;
import com.mark1.tax.engine.Regime;
import com.mark1.tax.engine.TaxCalculator;
import com.mark1.tax.engine.TaxComparison;
import com.mark1.tax.engine.TaxProfile;
import com.mark1.tax.engine.TaxResult;
import com.mark1.tax.rules.TaxRules;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Component
public class RecommendationEngine {

    private final TaxCalculator calculator;

    public RecommendationEngine(TaxCalculator calculator) {
        this.calculator = calculator;
    }

    public List<Recommendation> recommend(TaxProfile profile, TaxRules rules) {
        TaxComparison current = calculator.compare(profile, rules);
        BigDecimal newTax = current.newRegime().totalTaxLiability();
        List<Recommendation> items = new ArrayList<>();

        addInvestment(items, profile, rules, current, "80c", rules.label("investments"),
                "Section " + rules.label("investments") + " investments",
                rules.limits().section80cCombined().subtract(profile.deductions().section80C().add(profile.deductions().section80CCC()).add(profile.deductions().section80CCD1())),
                "ELSS mutual funds, PPF, life insurance premium, tax-saver FD, or employee EPF",
                "ELSS is locked for 3 years. PPF is locked for 15 years.",
                "Market risk for ELSS. PPF and tax-saver FDs are lower risk.",
                deductions -> deductions.withSection80C(rules.limits().section80cCombined()));

        addInvestment(items, profile, rules, current, "80ccd1b", rules.label("nps"),
                "Additional NPS contribution",
                rules.limits().section80ccd1b().subtract(profile.deductions().section80CCD1B()),
                "NPS Tier I",
                "Locked until retirement, with limited partial withdrawal.",
                "Market-linked pension corpus.",
                deductions -> deductions.withSection80CCD1B(rules.limits().section80ccd1b()));

        BigDecimal healthLimit = rules.section80dLimit(profile.deductions().selfSenior(), false, false);
        addInvestment(items, profile, rules, current, "80d", rules.label("healthInsurance"),
                "Health insurance",
                healthLimit.subtract(profile.deductions().section80D()),
                "Family floater. A separate parents' policy can raise the limit.",
                "The policy has to be kept in force.",
                "Premiums rise with age. This is insurance, not an investment return.",
                deductions -> deductions.withSection80D(healthLimit));

        BigDecimal npsRoom = employerNpsRoom(profile, rules);
        if (npsRoom.signum() > 0 && profile.income().basicPlusDa().signum() > 0) {
            TaxProfile filled = profile.withDeductions(profile.deductions().withSection80CCD2(
                    profile.deductions().section80CCD2().add(npsRoom)));
            TaxResult filledNew = calculator.calculate(filled, rules, Regime.NEW);
            BigDecimal saved = newTax.subtract(filledNew.totalTaxLiability());
            if (saved.signum() > 0) {
                items.add(new Recommendation(
                        "employer-nps",
                        rules.label("nps"),
                        "Employer NPS contribution",
                        "Asking HR to put " + Money.format(npsRoom) + " of CTC into employer NPS saves "
                                + Money.format(saved) + " under the new regime as well. The basic pay used here is only what this Form 16 annexure showed.",
                        npsRoom,
                        saved,
                        Regime.NEW,
                        false,
                        "Employer contribution to NPS Tier I",
                        "Locked until retirement.",
                        "It reduces take-home pay unless CTC is restructured."
                ));
            }
        }

        if (profile.income().hraReceived().compareTo(profile.income().hraExemption()) > 0) {
            items.add(new Recommendation(
                    "hra",
                    "10(13A)",
                    "House rent allowance",
                    "This Form 16 shows HRA of " + Money.format(profile.income().hraReceived())
                            + " and an exemption of " + Money.format(profile.income().hraExemption())
                            + ". The new regime cannot exempt HRA. Under the old regime, rent receipts can. Send yearly rent in a what-if calculation.",
                    null,
                    Money.ZERO,
                    Regime.OLD,
                    false,
                    "Rent receipts and the landlord's PAN if rent is above ₹1,00,000 a year",
                    "None",
                    "Needs real rent. A higher exemption only helps if the old regime becomes cheaper."
            ));
        }

        items.add(breakEven(profile, rules, current));
        return items.stream()
                .sorted(Comparator.comparing(Recommendation::taxSaved, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    private void addInvestment(
            List<Recommendation> items,
            TaxProfile profile,
            TaxRules rules,
            TaxComparison current,
            String id,
            String section,
            String title,
            BigDecimal headroom,
            String examples,
            String lockIn,
            String risk,
            java.util.function.UnaryOperator<Deductions> fill
    ) {
        if (headroom.signum() <= 0) {
            return;
        }
        TaxProfile filled = profile.withDeductions(fill.apply(profile.deductions()));
        TaxResult oldFilled = calculator.calculate(filled, rules, Regime.OLD);
        BigDecimal savedOnOld = current.oldRegime().totalTaxLiability().subtract(oldFilled.totalTaxLiability());
        boolean beatsNew = oldFilled.totalTaxLiability().compareTo(current.newRegime().totalTaxLiability()) < 0;
        String detail = "You have " + Money.format(headroom) + " left under Section " + section
                + ". Using it saves " + Money.format(savedOnOld) + " under the old regime. "
                + regimeSentence(oldFilled.totalTaxLiability(), current.newRegime().totalTaxLiability());
        items.add(new Recommendation(id, section, title, detail, headroom, savedOnOld, Regime.OLD, beatsNew, examples, lockIn, risk));
    }

    private Recommendation breakEven(TaxProfile profile, TaxRules rules, TaxComparison current) {
        Deductions filled = profile.deductions()
                .withSection80C(rules.limits().section80cCombined())
                .withSection80CCD1B(rules.limits().section80ccd1b())
                .withSection80D(rules.section80dLimit(profile.deductions().selfSenior(), false, false));
        BigDecimal invested = rules.limits().section80cCombined()
                .add(rules.limits().section80ccd1b())
                .add(rules.section80dLimit(profile.deductions().selfSenior(), false, false))
                .subtract(profile.deductions().section80C())
                .subtract(profile.deductions().section80CCD1B())
                .subtract(profile.deductions().section80D());
        TaxResult oldFilled = calculator.calculate(profile.withDeductions(filled), rules, Regime.OLD);
        BigDecimal gap = oldFilled.totalTaxLiability().subtract(current.newRegime().totalTaxLiability());
        boolean oldWins = gap.signum() < 0;
        String detail = "Putting the remaining Section " + rules.label("investments") + ", additional NPS, and health-insurance room to work ("
                + Money.format(Money.max(Money.ZERO, invested)) + ") makes old-regime tax " + Money.format(oldFilled.totalTaxLiability())
                + ". " + regimeSentence(oldFilled.totalTaxLiability(), current.newRegime().totalTaxLiability());
        BigDecimal saved = oldWins ? gap.abs() : Money.ZERO;
        return new Recommendation(
                "break-even",
                rules.label("newRegime"),
                "Old regime break-even",
                detail,
                Money.max(Money.ZERO, invested),
                saved,
                oldWins ? Regime.OLD : current.recommendedRegime(),
                oldWins,
                "ELSS or PPF, NPS Tier I, and a health insurance policy",
                "See the individual options.",
                "Only worth doing if the old regime becomes the cheaper one, or you wanted the product anyway."
        );
    }

    private static BigDecimal employerNpsRoom(TaxProfile profile, TaxRules rules) {
        if (profile.income().basicPlusDa().signum() == 0) {
            return Money.ZERO;
        }
        BigDecimal cap = Money.min(
                Money.roundRupee(Money.percent(profile.income().basicPlusDa(), rules.employerNpsPercent(Regime.NEW))),
                rules.employerContributionCap());
        return Money.max(Money.ZERO, cap.subtract(profile.deductions().section80CCD2()));
    }

    private static String regimeSentence(BigDecimal oldTax, BigDecimal newTax) {
        int comparison = oldTax.compareTo(newTax);
        if (comparison < 0) {
            return "That makes the old regime cheaper by " + Money.format(newTax.subtract(oldTax)) + ".";
        }
        if (comparison > 0) {
            return "Even after this, the new regime is still " + Money.format(oldTax.subtract(newTax)) + " cheaper.";
        }
        return "Both regimes cost the same after this.";
    }
}
