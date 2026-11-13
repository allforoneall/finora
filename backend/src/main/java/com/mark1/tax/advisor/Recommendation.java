package com.mark1.tax.advisor;

import com.mark1.tax.engine.Regime;

import java.math.BigDecimal;

public record Recommendation(
        String id,
        String section,
        String title,
        String detail,
        BigDecimal headroom,
        BigDecimal taxSaved,
        Regime regime,
        boolean changesRecommendedRegime,
        String examples,
        String lockIn,
        String risk
) {
}
