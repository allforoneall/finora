package com.mark1.tax.planner.withdraw;

import com.mark1.tax.engine.Money;
import com.mark1.tax.planner.Disclosures;
import com.mark1.tax.planner.PlannerContext;
import com.mark1.tax.planner.portfolio.Portfolio.Holding;
import com.mark1.tax.planner.portfolio.Portfolio.Lot;
import com.mark1.tax.planner.tax.CapitalGainsCalculator;
import com.mark1.tax.planner.tax.CapitalGainsCalculator.CapitalGainsTax;
import com.mark1.tax.planner.tax.GainBucket;
import com.mark1.tax.planner.tax.SaleSimulator;
import com.mark1.tax.planner.tax.SaleSimulator.HoldingSale;
import com.mark1.tax.planner.tax.SaleSimulator.LotSale;
import com.mark1.tax.planner.withdraw.WithdrawalPlan.Leg;
import com.mark1.tax.planner.withdraw.WithdrawalPlan.Retain;
import com.mark1.tax.planner.withdraw.WithdrawalPlan.Strategy;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/** Finds which holdings to sell to raise an amount with the least tax, exit load and charges. */
@Component
public class WithdrawalPlanner {

    public static final String LOWEST_COST = "lowest-cost";
    public static final String PROPORTIONAL = "proportional";
    public static final String SINGLE = "single";
    public static final String EVERYTHING = "everything";
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal TOLERANCE = BigDecimal.ONE;
    /** Short-term lots this close to turning long-term are worth waiting for. */
    private static final int WAIT_DAYS = 60;

    private final SaleSimulator simulator;
    private final CapitalGainsCalculator gains;

    public WithdrawalPlanner(SaleSimulator simulator, CapitalGainsCalculator gains) {
        this.simulator = simulator;
        this.gains = gains;
    }

    public WithdrawalPlan plan(PlannerContext ctx, BigDecimal amount) {
        List<Holding> all = ctx.portfolio().holdings().stream().filter(h -> h.value().signum() > 0).toList();
        BigDecimal value = Money.roundRupee(ctx.portfolio().value());
        List<String> warnings = new ArrayList<>(ctx.warnings());
        List<Holding> sellable = all.stream().filter(h -> !h.kept()).toList();
        if (netOfEverything(ctx, sellable).compareTo(amount) < 0 && sellable.size() < all.size()) {
            warnings.add("The holdings you didn't mark to keep can't cover this amount, so kept holdings are included.");
            sellable = all;
        }

        List<Strategy> strategies = new ArrayList<>();
        Strategy lowest = lowestCost(ctx, amount, sellable, h -> true);
        strategies.add(lowest);
        strategies.add(proportional(ctx, amount, sellable));
        single(ctx, amount, sellable).ifPresent(strategies::add);
        strategies.add(everything(ctx, all, amount));

        Strategy best = strategies.stream()
                .filter(Strategy::covers)
                .filter(s -> !s.id().equals(EVERYTHING) || strategies.stream().noneMatch(o -> o.covers() && !o.id().equals(EVERYTHING)))
                .min(Comparator.comparing(Strategy::totalCost).thenComparing(s -> s.legs().size()))
                .orElse(null);
        List<Strategy> ordered = new ArrayList<>(strategies);
        if (best != null) {
            ordered.remove(best);
            ordered.add(0, best);
        }

        List<String> reasons = new ArrayList<>();
        String summary;
        if (all.isEmpty()) {
            summary = "Add your investments first, so there is something to plan with.";
        } else if (best == null) {
            summary = "Selling everything raises " + Money.format(strategies.get(strategies.size() - 1).netReceived())
                    + " after charges, short of the " + Money.format(amount) + " you need.";
        } else {
            summary = summary(best, amount);
            reasons.addAll(reasons(ctx, best, strategies));
        }
        return new WithdrawalPlan(amount, value, best == null ? null : best.id(), summary, reasons, ordered,
                retain(ctx, all, best), warnings, ctx.sources(), Disclosures.GENERAL);
    }

    /** The cheapest way to raise {@code amount} from {@code holdings}, as used by the funding planner too. */
    public Strategy lowestCost(PlannerContext ctx, BigDecimal amount, List<Holding> holdings, Predicate<Holding> eligible) {
        List<Holding> pool = holdings.stream().filter(eligible).toList();
        BigDecimal target = amount;
        Strategy result = null;
        for (int attempt = 0; attempt < 5; attempt++) {
            Map<String, BigDecimal> gross = greedy(ctx, pool, target, false);
            result = evaluate(LOWEST_COST, "Lowest tax and charges",
                    "Sells the units that cost the least tax, exit load and charges first, oldest units first within each holding.",
                    ctx, pool, gross, amount);
            BigDecimal shortBy = amount.subtract(result.netReceived());
            if (shortBy.compareTo(TOLERANCE) <= 0 || gross.isEmpty()) {
                break;
            }
            target = target.add(shortBy).add(TOLERANCE);
        }
        return result;
    }

    /** Sells only units whose gains are tax-free (losses, or long-term gains within the exemption) and have no exit load. */
    public Strategy taxFreeOnly(PlannerContext ctx, BigDecimal amount, List<Holding> holdings) {
        Map<String, BigDecimal> gross = greedy(ctx, holdings, amount, true);
        return evaluate("tax-free", "Tax-free units only",
                "Sells only units that can be sold without tax or exit load.", ctx, holdings, gross, amount);
    }

    private Strategy proportional(PlannerContext ctx, BigDecimal amount, List<Holding> holdings) {
        BigDecimal total = holdings.stream().map(Holding::value).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal fraction = total.signum() == 0 ? BigDecimal.ZERO : amount.divide(total, 10, RoundingMode.HALF_UP);
        Strategy result = null;
        for (int attempt = 0; attempt < 6; attempt++) {
            BigDecimal f = fraction.min(BigDecimal.ONE);
            Map<String, BigDecimal> gross = new LinkedHashMap<>();
            holdings.forEach(h -> gross.put(h.id(), h.value().multiply(f)));
            result = evaluate(PROPORTIONAL, "Keep your mix",
                    "Sells the same share of every holding, so your allocation stays as it is.", ctx, holdings, gross, amount);
            if (result.netReceived().signum() == 0 || f.compareTo(BigDecimal.ONE) >= 0
                    || amount.subtract(result.netReceived()).abs().compareTo(TOLERANCE) <= 0) {
                break;
            }
            fraction = fraction.multiply(amount).divide(result.netReceived(), 10, RoundingMode.HALF_UP);
        }
        return result;
    }

    /** The cheapest single holding that covers the amount alone. */
    private Optional<Strategy> single(PlannerContext ctx, BigDecimal amount, List<Holding> holdings) {
        Strategy best = null;
        for (Holding holding : holdings) {
            Strategy candidate = lowestCost(ctx, amount, List.of(holding), h -> true);
            if (candidate.covers() && (best == null || candidate.totalCost().compareTo(best.totalCost()) < 0)) {
                best = candidate;
            }
        }
        if (best == null) {
            return Optional.empty();
        }
        Strategy s = best;
        return Optional.of(new Strategy(SINGLE, "Sell from one holding",
                "Raises the whole amount from " + s.legs().get(0).name() + ", the cheapest single holding to sell.",
                s.covers(), s.legs(), s.grossSale(), s.shortTermGain(), s.longTermGain(), s.exemptionUsed(), s.lossSetOff(),
                s.tax(), s.exitLoad(), s.charges(), s.netReceived(), s.afterTax(), s.totalCost(), s.remainingValue()));
    }

    private Strategy everything(PlannerContext ctx, List<Holding> holdings, BigDecimal amount) {
        Map<String, BigDecimal> gross = new LinkedHashMap<>();
        holdings.forEach(h -> gross.put(h.id(), h.value()));
        return evaluate(EVERYTHING, "Sell everything",
                "Sells every holding. Shown for comparison: it raises more than you need and pays tax on all gains.",
                ctx, holdings, gross, amount);
    }

    private BigDecimal netOfEverything(PlannerContext ctx, List<Holding> holdings) {
        return holdings.stream().map(h -> simulator.sellAll(h, ctx.today(), ctx.portfolio().finances()).net())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Gross sale value per holding, picking the next lot (oldest first within a holding) with the lowest cost per
     * rupee raised until the net amount is covered.
     */
    private Map<String, BigDecimal> greedy(PlannerContext ctx, List<Holding> holdings, BigDecimal amount, boolean taxFreeOnly) {
        Map<String, Integer> lotIndex = new HashMap<>();
        Map<String, BigDecimal> usedInLot = new HashMap<>();
        Map<String, BigDecimal> gross = new LinkedHashMap<>();
        BigDecimal exemptionLeft = ctx.exemptionLeft();
        BigDecimal remaining = amount;
        BigDecimal cess = gains.cessFactor();
        for (int step = 0; step < 5000 && remaining.compareTo(new BigDecimal("0.5")) > 0; step++) {
            Holding pick = null;
            LotSale pickSale = null;
            BigDecimal pickRate = null;
            BigDecimal pickCostRate = null;
            for (Holding holding : holdings) {
                int index = lotIndex.getOrDefault(holding.id(), 0);
                if (index >= holding.lots().size() || holding.currentPrice().signum() <= 0) {
                    continue;
                }
                Lot lot = holding.lots().get(index);
                BigDecimal units = lot.units().subtract(usedInLot.getOrDefault(holding.id(), BigDecimal.ZERO));
                LotSale sale = simulator.lotSale(holding, lot, units, ctx.today());
                if (sale.saleValue().signum() <= 0) {
                    continue;
                }
                BigDecimal taxable = sale.gain();
                if (sale.bucket() == GainBucket.EQUITY_LONG && taxable.signum() > 0) {
                    taxable = taxable.subtract(exemptionLeft).max(BigDecimal.ZERO);
                }
                BigDecimal tax = taxable.multiply(gains.rate(sale.bucket(), ctx.slabRatePercent())).multiply(cess)
                        .divide(HUNDRED, 6, RoundingMode.HALF_UP);
                BigDecimal charges = simulator.charges(holding.kind(), sale.saleValue(), ctx.portfolio().finances());
                BigDecimal costRate = sale.exitLoad().add(charges).divide(sale.saleValue(), 8, RoundingMode.HALF_UP);
                if (taxFreeOnly && (tax.signum() > 0 || sale.exitLoad().signum() > 0)) {
                    continue;
                }
                BigDecimal rate = costRate.add(tax.divide(sale.saleValue(), 8, RoundingMode.HALF_UP));
                if (pickRate == null || rate.compareTo(pickRate) < 0) {
                    pick = holding;
                    pickSale = sale;
                    pickRate = rate;
                    pickCostRate = costRate;
                }
            }
            if (pick == null) {
                break;
            }
            BigDecimal keepShare = BigDecimal.ONE.subtract(pickCostRate);
            BigDecimal needGross = keepShare.signum() > 0 ? remaining.divide(keepShare, 6, RoundingMode.HALF_UP) : remaining;
            BigDecimal take = pickSale.saleValue().min(needGross);
            BigDecimal share = take.divide(pickSale.saleValue(), 10, RoundingMode.HALF_UP);
            gross.merge(pick.id(), take, BigDecimal::add);
            if (pickSale.bucket() == GainBucket.EQUITY_LONG && pickSale.gain().signum() > 0) {
                exemptionLeft = exemptionLeft.subtract(pickSale.gain().multiply(share)).max(BigDecimal.ZERO);
            }
            remaining = remaining.subtract(take.multiply(keepShare));
            if (take.compareTo(pickSale.saleValue()) >= 0) {
                lotIndex.merge(pick.id(), 1, Integer::sum);
                usedInLot.remove(pick.id());
            } else {
                usedInLot.merge(pick.id(), pickSale.units().multiply(share), BigDecimal::add);
            }
        }
        return gross;
    }

    private Strategy evaluate(String id, String title, String description, PlannerContext ctx, List<Holding> holdings,
                              Map<String, BigDecimal> gross, BigDecimal amount) {
        List<HoldingSale> sales = new ArrayList<>();
        for (Holding holding : holdings) {
            BigDecimal value = gross.getOrDefault(holding.id(), BigDecimal.ZERO);
            if (value.compareTo(new BigDecimal("0.01")) < 0) {
                continue;
            }
            boolean whole = value.compareTo(holding.value().subtract(new BigDecimal("0.01"))) >= 0;
            sales.add(whole ? simulator.sellAll(holding, ctx.today(), ctx.portfolio().finances())
                    : simulator.sell(holding, value, ctx.today(), ctx.portfolio().finances()));
        }
        return strategy(id, title, description, ctx, holdings, sales, amount);
    }

    private Strategy strategy(String id, String title, String description, PlannerContext ctx, List<Holding> holdings,
                              List<HoldingSale> sales, BigDecimal amount) {
        List<LotSale> lots = sales.stream().flatMap(s -> s.lots().stream()).toList();
        CapitalGainsTax tax = gains.tax(lots, ctx.slabRatePercent(), ctx.exemptionLeft());
        Map<String, Holding> byId = new HashMap<>();
        holdings.forEach(h -> byId.put(h.id(), h));
        List<Leg> legs = sales.stream().map(s -> new Leg(s.holdingId(), s.name(), s.kind(), s.units().setScale(3, RoundingMode.HALF_UP),
                Money.roundRupee(s.gross()), Money.roundRupee(s.shortTermGain()), Money.roundRupee(s.longTermGain()),
                Money.roundRupee(s.exitLoad()), Money.roundRupee(s.charges()), Money.roundRupee(s.net()),
                s.units().compareTo(byId.get(s.holdingId()).units()) >= 0)).toList();
        BigDecimal grossSale = sum(sales, HoldingSale::gross);
        BigDecimal exitLoad = sum(sales, HoldingSale::exitLoad);
        BigDecimal charges = sum(sales, HoldingSale::charges);
        BigDecimal net = sum(sales, HoldingSale::net);
        BigDecimal netRounded = Money.roundRupee(net);
        return new Strategy(id, title, description, net.add(TOLERANCE).compareTo(amount) >= 0 && !sales.isEmpty(), legs,
                Money.roundRupee(grossSale), tax.shortTermGain(), tax.longTermGain(), tax.exemptionUsed(), tax.lossSetOff(),
                tax.tax(), Money.roundRupee(exitLoad), Money.roundRupee(charges), netRounded,
                netRounded.subtract(tax.tax()), Money.roundRupee(tax.tax().add(exitLoad).add(charges)),
                Money.roundRupee(ctx.portfolio().value().subtract(grossSale)));
    }

    private static BigDecimal sum(List<HoldingSale> sales, java.util.function.Function<HoldingSale, BigDecimal> field) {
        return sales.stream().map(field).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String summary(Strategy best, BigDecimal amount) {
        String what = best.legs().size() == 1
                ? "Sell " + best.legs().get(0).name()
                : "Sell from " + best.legs().size() + " holdings";
        return what + " to raise " + Money.format(amount) + ". Estimated tax " + Money.format(best.tax())
                + ", exit load and charges " + Money.format(best.exitLoad().add(best.charges())) + ".";
    }

    private List<String> reasons(PlannerContext ctx, Strategy best, List<Strategy> all) {
        List<String> reasons = new ArrayList<>();
        if (best.exemptionUsed().signum() > 0) {
            reasons.add(Money.format(best.exemptionUsed()) + " of long-term equity gains fall within the yearly tax-free limit"
                    + (ctx.exemptionLeft().compareTo(best.exemptionUsed()) > 0
                    ? ", leaving " + Money.format(ctx.exemptionLeft().subtract(best.exemptionUsed())) + " of it for later this year."
                    : "."));
        }
        if (best.lossSetOff().signum() > 0) {
            reasons.add("Units sold at a loss cancel out " + Money.format(best.lossSetOff()) + " of gains.");
        }
        all.stream().filter(s -> s != best && s.covers() && !s.id().equals(EVERYTHING)).forEach(other -> {
            BigDecimal saved = other.totalCost().subtract(best.totalCost());
            if (saved.signum() > 0) {
                reasons.add("Costs " + Money.format(saved) + " less than \"" + other.title() + "\".");
            }
        });
        if (best.shortTermGain().signum() > 0) {
            reasons.add("Includes " + Money.format(best.shortTermGain()) + " of short-term gains, which are taxed at a higher rate.");
        }
        return reasons;
    }

    private List<Retain> retain(PlannerContext ctx, List<Holding> holdings, Strategy best) {
        List<Retain> keep = new ArrayList<>();
        java.util.Set<String> sold = new java.util.HashSet<>();
        if (best != null) {
            best.legs().forEach(leg -> sold.add(leg.holdingId()));
        }
        BigDecimal cess = gains.cessFactor();
        for (Holding holding : holdings) {
            HoldingSale all = simulator.sellAll(holding, ctx.today(), ctx.portfolio().finances());
            Optional<LotSale> soon = all.lots().stream()
                    .filter(l -> l.daysToLongTerm() != null && l.daysToLongTerm() <= WAIT_DAYS && l.gain().signum() > 0)
                    .findFirst();
            if (soon.isPresent()) {
                LotSale lot = soon.get();
                GainBucket later = holding.kind().equity() ? GainBucket.EQUITY_LONG : GainBucket.OTHER_LONG;
                BigDecimal saved = lot.gain().multiply(gains.rate(lot.bucket(), ctx.slabRatePercent()).subtract(gains.rate(later, ctx.slabRatePercent())))
                        .multiply(cess).divide(HUNDRED, 0, RoundingMode.HALF_UP);
                if (saved.signum() > 0) {
                    keep.add(new Retain(holding.id(), holding.name(), "Units bought on " + lot.bought() + " turn long-term in "
                            + lot.daysToLongTerm() + " days. Waiting till then could save about " + Money.format(saved) + " of tax on them."));
                    continue;
                }
            }
            if (sold.contains(holding.id())) {
                continue;
            }
            if (holding.kept()) {
                keep.add(new Retain(holding.id(), holding.name(), "You marked this to keep."));
                continue;
            }
            CapitalGainsTax tax = gains.tax(all.lots(), ctx.slabRatePercent(), BigDecimal.ZERO);
            if (holding.kind().equity() && tax.tax().signum() > 0 && all.gross().signum() > 0
                    && tax.tax().multiply(new BigDecimal("20")).compareTo(all.gross()) > 0) {
                keep.add(new Retain(holding.id(), holding.name(), "Selling it would cost about " + Money.format(tax.tax())
                        + " in tax on its gains. Keeping it lets those gains keep compounding."));
            }
        }
        return keep.stream().limit(4).toList();
    }
}
