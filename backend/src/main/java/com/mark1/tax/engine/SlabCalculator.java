package com.mark1.tax.engine;

import com.mark1.tax.rules.TaxRules;

import java.math.BigDecimal;
import java.util.List;

public final class SlabCalculator {

    private SlabCalculator() {
    }

    public static BigDecimal tax(BigDecimal taxableIncome, List<TaxRules.Slab> slabs) {
        BigDecimal remaining = Money.nz(taxableIncome);
        BigDecimal previousLimit = Money.ZERO;
        BigDecimal tax = Money.ZERO;
        for (TaxRules.Slab slab : slabs) {
            if (remaining.signum() <= 0) {
                break;
            }
            BigDecimal width = slab.upTo() == null
                    ? remaining
                    : slab.upTo().subtract(previousLimit).max(Money.ZERO);
            BigDecimal slice = remaining.min(width);
            tax = tax.add(Money.percent(slice, slab.percent()));
            remaining = remaining.subtract(slice);
            if (slab.upTo() != null) {
                previousLimit = slab.upTo();
            }
        }
        return Money.roundRupee(tax);
    }
}
