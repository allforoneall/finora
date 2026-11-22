package com.mark1.tax.planner.tax;

import com.mark1.tax.engine.Money;
import com.mark1.tax.planner.PlannerRules;
import com.mark1.tax.planner.tax.SaleSimulator.LotSale;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Tax on a set of sales made together. Losses are set off first where they save the most: long-term losses only
 * against long-term gains, short-term losses against any gain. The equity long-term exemption applies last.
 */
@Component
public class CapitalGainsCalculator {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final PlannerRules rules;

    public CapitalGainsCalculator(PlannerRules rules) {
        this.rules = rules;
    }

    /**
     * @param slabRatePercent rate on the next rupee of ordinary income
     * @param exemptionLeft   equity long-term exemption still unused this tax year
     */
    public CapitalGainsTax tax(Collection<LotSale> lots, BigDecimal slabRatePercent, BigDecimal exemptionLeft) {
        Map<GainBucket, BigDecimal> net = new EnumMap<>(GainBucket.class);
        for (GainBucket bucket : GainBucket.values()) {
            net.put(bucket, BigDecimal.ZERO);
        }
        lots.forEach(lot -> net.merge(lot.bucket(), lot.gain(), BigDecimal::add));

        Map<GainBucket, BigDecimal> taxable = new EnumMap<>(GainBucket.class);
        BigDecimal shortLoss = BigDecimal.ZERO;
        BigDecimal longLoss = BigDecimal.ZERO;
        for (GainBucket bucket : GainBucket.values()) {
            BigDecimal value = net.get(bucket);
            taxable.put(bucket, value.max(BigDecimal.ZERO));
            if (value.signum() < 0) {
                if (bucket.longTerm()) {
                    longLoss = longLoss.add(value.negate());
                } else {
                    shortLoss = shortLoss.add(value.negate());
                }
            }
        }
        BigDecimal lossUsed = BigDecimal.ZERO;
        BigDecimal before = longLoss.add(shortLoss);
        longLoss = setOff(longLoss, taxable, List.of(GainBucket.OTHER_LONG, GainBucket.EQUITY_LONG));
        List<GainBucket> byRate = new ArrayList<>(List.of(GainBucket.SLAB, GainBucket.EQUITY_SHORT, GainBucket.OTHER_LONG));
        byRate.sort(Comparator.comparing((GainBucket b) -> rate(b, slabRatePercent)).reversed());
        byRate.add(GainBucket.EQUITY_LONG);
        shortLoss = setOff(shortLoss, taxable, byRate);
        lossUsed = before.subtract(longLoss).subtract(shortLoss);

        BigDecimal equityLong = taxable.get(GainBucket.EQUITY_LONG);
        BigDecimal exempt = equityLong.min(exemptionLeft.max(BigDecimal.ZERO));
        taxable.put(GainBucket.EQUITY_LONG, equityLong.subtract(exempt));

        BigDecimal tax = BigDecimal.ZERO;
        for (GainBucket bucket : GainBucket.values()) {
            tax = tax.add(taxable.get(bucket).multiply(rate(bucket, slabRatePercent)).divide(HUNDRED, 6, RoundingMode.HALF_UP));
        }
        BigDecimal cess = tax.multiply(rules.capitalGains().cessPercent()).divide(HUNDRED, 6, RoundingMode.HALF_UP);

        BigDecimal shortGain = net.get(GainBucket.EQUITY_SHORT).add(net.get(GainBucket.SLAB));
        BigDecimal longGain = net.get(GainBucket.EQUITY_LONG).add(net.get(GainBucket.OTHER_LONG));
        Map<GainBucket, BigDecimal> rounded = new EnumMap<>(GainBucket.class);
        taxable.forEach((bucket, value) -> rounded.put(bucket, Money.roundRupee(value)));
        return new CapitalGainsTax(Money.roundRupee(shortGain), Money.roundRupee(longGain), Map.copyOf(rounded),
                Money.roundRupee(exempt), Money.roundRupee(lossUsed), Money.roundRupee(longLoss.add(shortLoss)),
                Money.roundRupee(tax.add(cess)));
    }

    /** Yearly percent applied to a gain in this bucket, before cess. */
    public BigDecimal rate(GainBucket bucket, BigDecimal slabRatePercent) {
        PlannerRules.CapitalGains cg = rules.capitalGains();
        return switch (bucket) {
            case EQUITY_SHORT -> cg.equityShortTermPercent();
            case EQUITY_LONG, OTHER_LONG -> cg.longTermPercent();
            case SLAB -> slabRatePercent;
        };
    }

    public BigDecimal cessFactor() {
        return BigDecimal.ONE.add(rules.capitalGains().cessPercent().divide(HUNDRED, 6, RoundingMode.HALF_UP));
    }

    private static BigDecimal setOff(BigDecimal loss, Map<GainBucket, BigDecimal> taxable, List<GainBucket> order) {
        for (GainBucket bucket : order) {
            if (loss.signum() <= 0) {
                break;
            }
            BigDecimal used = loss.min(taxable.get(bucket));
            taxable.put(bucket, taxable.get(bucket).subtract(used));
            loss = loss.subtract(used);
        }
        return loss;
    }

    /**
     * @param taxableByBucket gains left to tax after set-off and exemption
     * @param lossCarriedForward losses this sale leaves unused, which can be carried forward for 8 years if the
     *                           return is filed on time
     */
    public record CapitalGainsTax(BigDecimal shortTermGain, BigDecimal longTermGain, Map<GainBucket, BigDecimal> taxableByBucket,
                                  BigDecimal exemptionUsed, BigDecimal lossSetOff, BigDecimal lossCarriedForward,
                                  BigDecimal tax) {
    }
}
