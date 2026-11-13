package com.mark1.tax.engine;

import java.math.BigDecimal;

public record TaxComparison(
        String year,
        TaxResult oldRegime,
        TaxResult newRegime,
        Regime recommendedRegime,
        Regime selectedRegime,
        BigDecimal savingsByChoosingRecommended
) {
}
