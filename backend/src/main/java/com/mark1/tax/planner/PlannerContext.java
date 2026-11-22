package com.mark1.tax.planner;

import com.mark1.tax.planner.portfolio.Portfolio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Inputs every planner shares.
 *
 * @param slabRatePercent rate on the next rupee of ordinary income, before cess
 * @param exemptionLeft   equity long-term exemption still unused this tax year
 * @param sources         where each figure came from, with its date
 * @param warnings        missing or outdated inputs the user should know about
 */
public record PlannerContext(
        Portfolio portfolio,
        LocalDate today,
        String taxYear,
        BigDecimal slabRatePercent,
        boolean slabRateAssumed,
        BigDecimal exemptionLeft,
        List<DataPoint> sources,
        List<String> warnings
) {
}
