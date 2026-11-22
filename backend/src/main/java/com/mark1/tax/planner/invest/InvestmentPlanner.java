package com.mark1.tax.planner.invest;

import com.mark1.tax.engine.Money;
import com.mark1.tax.planner.DataPoint;
import com.mark1.tax.planner.Disclosures;
import com.mark1.tax.planner.PlannerContext;
import com.mark1.tax.planner.PlannerRules;
import com.mark1.tax.planner.PlannerRules.AssetClass;
import com.mark1.tax.planner.PlannerRules.Scenario;
import com.mark1.tax.planner.invest.InvestmentPlan.Allocation;
import com.mark1.tax.planner.invest.InvestmentPlan.Alternative;
import com.mark1.tax.planner.invest.InvestmentPlan.Projection;
import com.mark1.tax.planner.invest.InvestmentPlan.Staggered;
import com.mark1.tax.planner.loan.LoanMath;
import com.mark1.tax.planner.portfolio.Portfolio.Finances;
import com.mark1.tax.planner.portfolio.Portfolio.Holding;
import com.mark1.tax.planner.portfolio.Portfolio.RiskLevel;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Splits new money across asset classes by how long it can stay invested and how much fall the user can take.
 * The horizon decides first: money needed within a year never goes into equity, whatever equity returned before.
 */
@Component
public class InvestmentPlanner {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final Set<String> EQUITY = Set.of("EQUITY_INDEX", "EQUITY_FLEXI");
    private static final Set<String> EQUITY_TAXED = Set.of("EQUITY_INDEX", "EQUITY_FLEXI", "ARBITRAGE");
    private static final int EMERGENCY_MONTHS = 6;
    private static final int STAGGER_MONTHS = 6;
    private static final BigDecimal STAGGER_FROM = new BigDecimal("50000");

    private final PlannerRules rules;

    public InvestmentPlanner(PlannerRules rules) {
        this.rules = rules;
    }

    public InvestmentPlan plan(PlannerContext ctx, InvestRequest request) {
        BigDecimal amount = request.amount();
        int months = request.horizonMonths();
        Finances finances = ctx.portfolio().finances();
        boolean riskAssumed = request.risk() == null && finances.risk() == null;
        RiskLevel risk = request.risk() != null ? request.risk() : finances.risk() != null ? finances.risk() : RiskLevel.MODERATE;
        boolean liquid = Boolean.TRUE.equals(request.needsLiquidity());
        List<String> warnings = new ArrayList<>(ctx.warnings());
        List<String> reasons = new ArrayList<>();
        if (riskAssumed) {
            warnings.add("Your risk comfort isn't set, so this assumes moderate. Change it to see how the plan shifts.");
        }

        BigDecimal emergency = Money.ZERO;
        if (finances.monthlyExpenses() != null && finances.emergencyFund() != null) {
            BigDecimal target = finances.monthlyExpenses().multiply(BigDecimal.valueOf(EMERGENCY_MONTHS));
            BigDecimal shortfall = target.subtract(finances.emergencyFund());
            if (shortfall.signum() > 0) {
                emergency = Money.roundRupee(shortfall.min(amount));
                reasons.add("Your emergency fund is " + Money.format(shortfall) + " short of " + EMERGENCY_MONTHS
                        + " months of expenses, so " + Money.format(emergency) + " goes there first, in a liquid fund.");
            }
        } else {
            warnings.add("Add your monthly expenses and emergency savings: without " + EMERGENCY_MONTHS
                    + " months of expenses set aside, an emergency could force you to sell at a bad time.");
        }
        BigDecimal investable = amount.subtract(emergency);

        BigDecimal equityBefore = equityShare(ctx.portfolio().holdings(), BigDecimal.ZERO, BigDecimal.ZERO);
        Map<String, BigDecimal> mix = mix(months, risk, ctx.slabRatePercent(), liquid);
        BigDecimal baseEquity = equityPercent(mix);
        BigDecimal portfolioValue = ctx.portfolio().value();
        if (months >= 60 && portfolioValue.signum() > 0 && investable.signum() > 0) {
            BigDecimal existingEquity = ctx.portfolio().holdings().stream().filter(h -> h.kind().equity())
                    .map(Holding::value).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal wanted = baseEquity.multiply(portfolioValue.add(investable)).divide(HUNDRED, 2, RoundingMode.HALF_UP)
                    .subtract(existingEquity);
            BigDecimal gold = mix.getOrDefault("GOLD", BigDecimal.ZERO);
            BigDecimal tilted = wanted.multiply(HUNDRED).divide(investable, 0, RoundingMode.HALF_UP)
                    .max(BigDecimal.ZERO).min(HUNDRED.subtract(gold)).min(baseEquity.add(new BigDecimal("20")));
            if (tilted.subtract(baseEquity).abs().compareTo(new BigDecimal("5")) >= 0) {
                reasons.add("Your existing investments are " + equityBefore.setScale(0, RoundingMode.HALF_UP) + "% equity, so this money puts "
                        + tilted.setScale(0, RoundingMode.HALF_UP) + "% in equity instead of " + baseEquity.setScale(0, RoundingMode.HALF_UP)
                        + "%, to bring your overall mix close to " + baseEquity.setScale(0, RoundingMode.HALF_UP) + "%.");
                mix = withEquity(mix, tilted);
            }
        }

        List<Allocation> allocation = allocation(mix, investable, emergency, months, ctx.slabRatePercent());
        BigDecimal newEquity = allocation.stream().filter(a -> EQUITY.contains(a.assetId())).map(Allocation::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal equityAfter = equityShare(ctx.portfolio().holdings(), investable, newEquity);
        List<Projection> projections = new ArrayList<>();
        for (Scenario scenario : Scenario.values()) {
            projections.add(project(allocation, months, scenario, ctx.slabRatePercent()));
        }
        BigDecimal equityPct = newEquity.multiply(HUNDRED).divide(amount, 0, RoundingMode.HALF_UP);
        BigDecimal goldPct = allocation.stream().filter(a -> a.assetId().equals("GOLD")).map(Allocation::percent).findFirst().orElse(BigDecimal.ZERO);
        String overall = equityPct.add(goldPct.divide(new BigDecimal("2"))).compareTo(new BigDecimal("60")) > 0 ? "HIGH"
                : equityPct.add(goldPct.divide(new BigDecimal("2"))).compareTo(new BigDecimal("25")) > 0 ? "MEDIUM" : "LOW";

        if (months < 12) {
            reasons.add("You need this within a year, so none of it goes into equity: shares can fall 20–30% in months and there would be no time to recover.");
        } else if (months < 36 && equityPct.signum() > 0) {
            reasons.add("Only " + equityPct + "% goes into equity because " + months / 12 + " years is short for shares; the rest sits in steadier debt.");
        } else if (equityPct.signum() > 0) {
            reasons.add("With " + months / 12 + " years to go, equity has time to recover from falls and has the best chance of beating inflation.");
        }
        if (allocation.stream().anyMatch(a -> a.assetId().equals("ARBITRAGE"))) {
            reasons.add("At your " + ctx.slabRatePercent().stripTrailingZeros().toPlainString()
                    + "% slab, an arbitrage fund is taxed less than FD interest for a short stay.");
        }

        Projection moderate = projections.get(Scenario.MODERATE.ordinal());
        String summary = describe(allocation) + " At moderate returns, " + Money.format(amount) + " could be about "
                + Money.format(moderate.afterTax()) + " after tax in " + duration(months) + " (range "
                + Money.format(projections.get(0).afterTax()) + " to " + Money.format(projections.get(2).afterTax()) + "). Not guaranteed.";

        BigDecimal slab = ctx.slabRatePercent();
        List<Alternative> alternatives = new ArrayList<>();
        alternatives.add(alternative("Fixed deposits only", "No market risk; the interest is taxed every year at your slab rate.",
                Map.of("FD", HUNDRED), investable, emergency, months, slab));
        if (risk != RiskLevel.LOW) {
            RiskLevel lower = RiskLevel.values()[risk.ordinal() - 1];
            alternatives.add(alternative("Play it safer", "The " + lower.name().toLowerCase() + "-risk mix for this horizon: smaller falls, lower expected growth.",
                    mix(months, lower, slab, liquid), investable, emergency, months, slab));
        }
        if (risk != RiskLevel.HIGH && months >= 36) {
            RiskLevel higher = RiskLevel.values()[risk.ordinal() + 1];
            alternatives.add(alternative("Aim higher", "The " + higher.name().toLowerCase() + "-risk mix: more growth expected, deeper falls along the way.",
                    mix(months, higher, slab, liquid), investable, emergency, months, slab));
        }

        List<DataPoint> sources = new ArrayList<>(ctx.sources());
        sources.add(DataPoint.reference("Return, risk and cost assumptions for each asset class", "Planning ranges",
                rules.assetSource(), rules.reviewedOn(), ctx.today()));
        warnings.add("Historical returns aren't connected to a live market data feed yet; the ranges are long-run planning assumptions.");

        return new InvestmentPlan(amount, months, request.goal(), risk, riskAssumed, overall, summary, reasons, emergency,
                allocation, projections, staggered(allocation, months), equityBefore.setScale(0, RoundingMode.HALF_UP),
                equityAfter.setScale(0, RoundingMode.HALF_UP), alternatives, warnings, sources, Disclosures.GENERAL);
    }

    /** Percent per asset class for this horizon and risk level; adds up to 100. */
    Map<String, BigDecimal> mix(int months, RiskLevel risk, BigDecimal slabRate, boolean liquid) {
        int equity = months < 12 ? 0
                : months < 36 ? pick(risk, 0, 10, 20)
                : months < 60 ? pick(risk, 20, 35, 50)
                : months < 120 ? pick(risk, 30, 55, 70)
                : pick(risk, 40, 65, 80);
        int gold = months >= 36 ? pick(risk, 10, 10, 5) : 0;
        int debt = 100 - equity - gold;
        Map<String, BigDecimal> mix = new LinkedHashMap<>();
        if (months < 12) {
            if (liquid) {
                put(mix, "LIQUID", debt);
            } else if (slabRate.compareTo(new BigDecimal("20")) >= 0 && months >= 3) {
                put(mix, "ARBITRAGE", debt / 2);
                put(mix, "FD", debt - debt / 2);
            } else {
                put(mix, "LIQUID", debt / 2);
                put(mix, "FD", debt - debt / 2);
            }
        } else if (months < 36) {
            if (liquid) {
                put(mix, "SHORT_DEBT", debt);
            } else {
                put(mix, "SHORT_DEBT", debt / 2);
                put(mix, "FD", debt - debt / 2);
            }
        } else if (liquid) {
            put(mix, "SHORT_DEBT", debt);
        } else {
            int gsec = debt * 2 / 5;
            put(mix, "SHORT_DEBT", debt - gsec);
            put(mix, "GSEC", gsec);
        }
        if (equity > 0) {
            if (months >= 60 && risk == RiskLevel.HIGH) {
                int flexi = equity * 2 / 5;
                put(mix, "EQUITY_INDEX", equity - flexi);
                put(mix, "EQUITY_FLEXI", flexi);
            } else {
                put(mix, "EQUITY_INDEX", equity);
            }
        }
        put(mix, "GOLD", gold);
        return mix;
    }

    private static void put(Map<String, BigDecimal> mix, String asset, int percent) {
        if (percent > 0) {
            mix.merge(asset, BigDecimal.valueOf(percent), BigDecimal::add);
        }
    }

    private static int pick(RiskLevel risk, int low, int moderate, int high) {
        return switch (risk) {
            case LOW -> low;
            case MODERATE -> moderate;
            case HIGH -> high;
        };
    }

    private static BigDecimal equityPercent(Map<String, BigDecimal> mix) {
        return mix.entrySet().stream().filter(e -> EQUITY.contains(e.getKey())).map(Map.Entry::getValue).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Moves the equity share to {@code equity} percent, taking from or giving to debt in proportion. */
    private static Map<String, BigDecimal> withEquity(Map<String, BigDecimal> mix, BigDecimal equity) {
        BigDecimal oldEquity = equityPercent(mix);
        BigDecimal gold = mix.getOrDefault("GOLD", BigDecimal.ZERO);
        BigDecimal oldDebt = HUNDRED.subtract(oldEquity).subtract(gold);
        BigDecimal newDebt = HUNDRED.subtract(equity).subtract(gold);
        Map<String, BigDecimal> out = new LinkedHashMap<>();
        mix.forEach((asset, pct) -> {
            BigDecimal scaled;
            if (EQUITY.contains(asset)) {
                scaled = oldEquity.signum() == 0 ? equity : pct.multiply(equity).divide(oldEquity, 0, RoundingMode.HALF_UP);
            } else if (asset.equals("GOLD")) {
                scaled = pct;
            } else {
                scaled = oldDebt.signum() == 0 ? BigDecimal.ZERO : pct.multiply(newDebt).divide(oldDebt, 0, RoundingMode.HALF_UP);
            }
            if (scaled.signum() > 0) {
                out.put(asset, scaled);
            }
        });
        if (oldEquity.signum() == 0 && equity.signum() > 0) {
            out.put("EQUITY_INDEX", equity);
        }
        return out;
    }

    private List<Allocation> allocation(Map<String, BigDecimal> mix, BigDecimal investable, BigDecimal emergency, int months, BigDecimal slab) {
        Map<String, BigDecimal> amounts = new LinkedHashMap<>();
        if (emergency.signum() > 0) {
            amounts.put("LIQUID", emergency);
        }
        BigDecimal assigned = BigDecimal.ZERO;
        List<String> assets = new ArrayList<>(mix.keySet());
        for (int i = 0; i < assets.size(); i++) {
            String asset = assets.get(i);
            BigDecimal value = i == assets.size() - 1
                    ? investable.subtract(assigned)
                    : Money.roundRupee(investable.multiply(mix.get(asset)).divide(HUNDRED, 2, RoundingMode.HALF_UP));
            assigned = assigned.add(value);
            amounts.merge(asset, value, BigDecimal::add);
        }
        BigDecimal total = investable.add(emergency);
        List<Allocation> out = new ArrayList<>();
        amounts.forEach((asset, value) -> {
            if (value.signum() <= 0) {
                return;
            }
            AssetClass a = rules.asset(asset);
            BigDecimal percent = value.multiply(HUNDRED).divide(total, 0, RoundingMode.HALF_UP);
            String reason = asset.equals("LIQUID") && emergency.signum() > 0 && value.compareTo(emergency) == 0
                    ? "Completes your emergency fund, ready within a day."
                    : reason(asset, months, slab);
            out.add(new Allocation(asset, a.name(), percent, Money.roundRupee(value), reason, a.risk(), a.liquidity(), a.tax(),
                    a.costs(), a.drawdown(), a.returns()));
        });
        return out;
    }

    private static String reason(String asset, int months, BigDecimal slab) {
        return switch (asset) {
            case "LIQUID" -> "Ready to use within a day, with little chance of a loss.";
            case "ARBITRAGE" -> "Low risk, and taxed like equity, so at your " + slab.stripTrailingZeros().toPlainString()
                    + "% slab it keeps more after tax than FD interest.";
            case "FD" -> "A fixed, known return with no market risk.";
            case "SHORT_DEBT" -> "Steadier than shares, and tax is due only when you sell, unlike FD interest each year.";
            case "GSEC" -> "Backed by the Government of India; held to maturity, it locks in today's yield.";
            case "EQUITY_INDEX" -> months >= 36
                    ? "Owns India's largest companies at very low cost. Over " + months / 12 + "+ years, equity has the best chance of beating inflation."
                    : "A small slice for growth, kept small because shares can fall 30% or more in a year.";
            case "EQUITY_FLEXI" -> "A fund manager can move across company sizes for potentially more growth, at a higher cost.";
            case "GOLD" -> "Often holds up when shares fall, which smooths the ride.";
            default -> "";
        };
    }

    private Projection project(List<Allocation> allocation, int months, Scenario scenario, BigDecimal slab) {
        BigDecimal value = BigDecimal.ZERO;
        BigDecimal invested = BigDecimal.ZERO;
        BigDecimal equityLongGain = BigDecimal.ZERO;
        BigDecimal tax = BigDecimal.ZERO;
        PlannerRules.CapitalGains cg = rules.capitalGains();
        for (Allocation a : allocation) {
            BigDecimal rate = rules.asset(a.assetId()).returnFor(scenario);
            BigDecimal end = LoanMath.grow(a.amount(), LoanMath.monthlyFromYearly(rate), months);
            BigDecimal gain = end.subtract(a.amount());
            value = value.add(end);
            invested = invested.add(a.amount());
            if (EQUITY_TAXED.contains(a.assetId())) {
                if (months > 12) {
                    equityLongGain = equityLongGain.add(gain);
                } else {
                    tax = tax.add(percent(gain, cg.equityShortTermPercent()));
                }
            } else if (a.assetId().equals("GOLD") && months > 12) {
                tax = tax.add(percent(gain, cg.longTermPercent()));
            } else {
                tax = tax.add(percent(gain, slab));
            }
        }
        BigDecimal taxableLong = equityLongGain.subtract(cg.equityLongTermExemption()).max(BigDecimal.ZERO);
        tax = tax.add(percent(taxableLong, cg.longTermPercent()));
        tax = tax.multiply(BigDecimal.ONE.add(cg.cessPercent().divide(HUNDRED))).max(BigDecimal.ZERO);
        BigDecimal yearly = blendedReturn(allocation, scenario);
        return new Projection(scenario, yearly, Money.roundRupee(value), Money.roundRupee(value.subtract(tax)),
                Money.roundRupee(value.subtract(invested)));
    }

    private BigDecimal blendedReturn(List<Allocation> allocation, Scenario scenario) {
        BigDecimal total = allocation.stream().map(Allocation::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.signum() == 0) {
            return BigDecimal.ZERO;
        }
        return allocation.stream().map(a -> a.amount().multiply(rules.asset(a.assetId()).returnFor(scenario)))
                .reduce(BigDecimal.ZERO, BigDecimal::add).divide(total, 1, RoundingMode.HALF_UP);
    }

    private Staggered staggered(List<Allocation> allocation, int months) {
        BigDecimal equity = allocation.stream().filter(a -> EQUITY.contains(a.assetId())).map(Allocation::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (equity.compareTo(STAGGER_FROM) < 0 || months < 36) {
            return null;
        }
        BigDecimal equityRate = allocation.stream().filter(a -> EQUITY.contains(a.assetId()))
                .map(a -> a.amount().multiply(rules.asset(a.assetId()).returnFor(Scenario.MODERATE)))
                .reduce(BigDecimal.ZERO, BigDecimal::add).divide(equity, 2, RoundingMode.HALF_UP);
        BigDecimal em = LoanMath.monthlyFromYearly(equityRate);
        BigDecimal lm = LoanMath.monthlyFromYearly(rules.asset("LIQUID").returnFor(Scenario.MODERATE));
        BigDecimal lump = LoanMath.grow(equity, em, months);
        BigDecimal tranche = equity.divide(BigDecimal.valueOf(STAGGER_MONTHS), 2, RoundingMode.HALF_UP);
        BigDecimal staggered = BigDecimal.ZERO;
        for (int j = 0; j < STAGGER_MONTHS; j++) {
            BigDecimal parked = LoanMath.grow(tranche, lm, j);
            staggered = staggered.add(LoanMath.grow(parked, em, months - j));
        }
        return new Staggered(Money.roundRupee(equity), STAGGER_MONTHS, Money.roundRupee(lump), Money.roundRupee(staggered),
                "Investing the equity part at once tends to end higher when markets rise. Moving it in over "
                        + STAGGER_MONTHS + " months from a liquid fund (an STP) gives up a little of that, but avoids putting "
                        + "everything in just before a fall.");
    }

    /** Built and taxed like the plan itself, emergency fund included, so the values compare directly. */
    private Alternative alternative(String title, String description, Map<String, BigDecimal> mix, BigDecimal investable,
                                    BigDecimal emergency, int months, BigDecimal slab) {
        List<Allocation> allocation = allocation(mix, investable, emergency, months, slab);
        BigDecimal[] values = new BigDecimal[3];
        for (Scenario scenario : Scenario.values()) {
            values[scenario.ordinal()] = project(allocation, months, scenario, slab).afterTax();
        }
        BigDecimal equity = allocation.stream().filter(a -> EQUITY.contains(a.assetId())).map(Allocation::percent)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Alternative(title, description, equity, values[0], values[1], values[2]);
    }

    private static BigDecimal equityShare(List<Holding> holdings, BigDecimal added, BigDecimal addedEquity) {
        BigDecimal total = holdings.stream().map(Holding::value).reduce(BigDecimal.ZERO, BigDecimal::add).add(added);
        if (total.signum() == 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal equity = holdings.stream().filter(h -> h.kind().equity()).map(Holding::value).reduce(BigDecimal.ZERO, BigDecimal::add).add(addedEquity);
        return equity.multiply(HUNDRED).divide(total, 2, RoundingMode.HALF_UP);
    }

    private static String describe(List<Allocation> allocation) {
        BigDecimal equity = BigDecimal.ZERO;
        BigDecimal gold = BigDecimal.ZERO;
        BigDecimal safe = BigDecimal.ZERO;
        for (Allocation a : allocation) {
            if (EQUITY.contains(a.assetId())) {
                equity = equity.add(a.amount());
            } else if (a.assetId().equals("GOLD")) {
                gold = gold.add(a.amount());
            } else {
                safe = safe.add(a.amount());
            }
        }
        List<String> parts = new ArrayList<>();
        if (safe.signum() > 0) {
            parts.add(Money.format(safe) + " in deposits and debt");
        }
        if (equity.signum() > 0) {
            parts.add(Money.format(equity) + " in equity");
        }
        if (gold.signum() > 0) {
            parts.add(Money.format(gold) + " in gold");
        }
        return "Put " + String.join(", ", parts) + ".";
    }

    private static String duration(int months) {
        if (months % 12 == 0) {
            int years = months / 12;
            return years + (years == 1 ? " year" : " years");
        }
        return months + " months";
    }

    private static BigDecimal percent(BigDecimal value, BigDecimal percent) {
        return value.multiply(percent).divide(HUNDRED, 6, RoundingMode.HALF_UP);
    }
}
