package com.mark1.tax.planner.money;

import com.mark1.tax.planner.money.MoneyPlan.Slice;
import com.mark1.tax.planner.portfolio.Portfolio.RiskLevel;

import java.util.ArrayList;
import java.util.List;

/** The target mix across fund types, chosen by stated risk, then age, then the saved risk setting. */
final class AllocationAgent {

    private static final int MAX_FUNDS = 6;

    enum Style { GROWTH, BALANCED, CAREFUL }

    record Allocation(Style style, String forWhom, List<Slice> slices, List<String> notes) {
    }

    private AllocationAgent() {
    }

    static Style style(Situation s) {
        if (s.riskStated() != null) {
            return byRisk(s.riskStated());
        }
        if (s.age() != null) {
            return s.age() <= 35 ? Style.GROWTH : s.age() <= 50 ? Style.BALANCED : Style.CAREFUL;
        }
        return s.savedRisk() != null ? byRisk(s.savedRisk()) : Style.GROWTH;
    }

    static Allocation allocate(Situation s) {
        Style style = style(s);
        String forWhom = switch (style) {
            case GROWTH -> s.age() != null
                    ? "For age " + s.age() + ", investing for 7 years or more"
                    : "Assuming you're under 35 and investing for 7 years or more";
            case BALANCED -> "For a balanced investor: about 36 to 50, or comfortable with medium risk";
            case CAREFUL -> "For a careful investor: over 50, or wanting low risk";
        };
        List<Slice> slices = switch (style) {
            case GROWTH -> List.of(
                    new Slice("Large cap / index", 35, 35, "Nifty 50 or Sensex index fund"),
                    new Slice("Flexi cap", 20, 20, "One flexi-cap fund"),
                    new Slice("Mid cap", 15, 15, "One mid-cap fund"),
                    new Slice("Small cap", 10, 10, "One small-cap fund, only for 7+ years"),
                    new Slice("Debt", 10, 15, "Short-duration debt fund, PPF or EPF"),
                    new Slice("Gold", 5, 10, "Gold ETF or gold fund"));
            case BALANCED -> List.of(
                    new Slice("Large cap / index", 40, 40, "Nifty 50 or Sensex index fund"),
                    new Slice("Flexi cap", 15, 15, "One flexi-cap fund"),
                    new Slice("Mid cap", 10, 10, "One mid-cap fund"),
                    new Slice("Small cap", 0, 5, "Optional"),
                    new Slice("Debt", 20, 25, "Short-duration debt fund, PPF or EPF"),
                    new Slice("Gold", 5, 10, "Gold ETF or gold fund"));
            case CAREFUL -> List.of(
                    new Slice("Large cap / index", 30, 30, "Nifty 50 or Sensex index fund"),
                    new Slice("Flexi cap", 10, 10, "One flexi-cap or balanced advantage fund"),
                    new Slice("Mid cap", 0, 5, "Optional"),
                    new Slice("Debt", 45, 50, "Short-duration debt fund, PPF, EPF or FDs"),
                    new Slice("Gold", 10, 10, "Gold ETF or gold fund"));
        };
        List<String> notes = new ArrayList<>();
        notes.add("5 or 6 funds in total are enough. More funds mostly hold the same stocks, so check what you own and "
                + "merge overlapping ones.");
        if (s.equityFundsHeld() > MAX_FUNDS) {
            notes.add("Your portfolio in Finora has " + s.equityFundsHeld() + " equity funds; merging the overlapping ones "
                    + "will make it easier to manage.");
        }
        if (s.profile().mentions().contains("gold")) {
            notes.add("The gold you already hold counts toward the gold share. Don't add more if it's already above 10%.");
        }
        return new Allocation(style, forWhom, slices, notes);
    }

    private static Style byRisk(RiskLevel risk) {
        return switch (risk) {
            case HIGH -> Style.GROWTH;
            case MODERATE -> Style.BALANCED;
            case LOW -> Style.CAREFUL;
        };
    }
}
