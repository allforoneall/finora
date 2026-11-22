package com.mark1.tax.planner.withdraw;

import com.mark1.tax.planner.DataPoint;
import com.mark1.tax.planner.portfolio.HoldingKind;

import java.math.BigDecimal;
import java.util.List;

/**
 * Ways of raising {@code amount} by selling, cheapest first in {@code strategies} after the recommended one.
 *
 * @param recommended id of the strategy in {@code strategies} the planner suggests, or null if none covers the amount
 * @param retain      holdings worth keeping, and why
 */
public record WithdrawalPlan(
        BigDecimal amount,
        BigDecimal portfolioValue,
        String recommended,
        String summary,
        List<String> reasons,
        List<Strategy> strategies,
        List<Retain> retain,
        List<String> warnings,
        List<DataPoint> sources,
        String disclaimer
) {

    /**
     * @param netReceived  what reaches the bank after exit loads and charges
     * @param afterTax     {@code netReceived} less the tax, which is paid later with the return or as advance tax
     * @param totalCost    tax, exit loads and charges together
     */
    public record Strategy(
            String id,
            String title,
            String description,
            boolean covers,
            List<Leg> legs,
            BigDecimal grossSale,
            BigDecimal shortTermGain,
            BigDecimal longTermGain,
            BigDecimal exemptionUsed,
            BigDecimal lossSetOff,
            BigDecimal tax,
            BigDecimal exitLoad,
            BigDecimal charges,
            BigDecimal netReceived,
            BigDecimal afterTax,
            BigDecimal totalCost,
            BigDecimal remainingValue
    ) {
    }

    /** What to sell from one holding. */
    public record Leg(String holdingId, String name, HoldingKind kind, BigDecimal units, BigDecimal grossSale,
                      BigDecimal shortTermGain, BigDecimal longTermGain, BigDecimal exitLoad, BigDecimal charges,
                      BigDecimal netReceived, boolean wholeHolding) {
    }

    public record Retain(String holdingId, String name, String reason) {
    }
}
