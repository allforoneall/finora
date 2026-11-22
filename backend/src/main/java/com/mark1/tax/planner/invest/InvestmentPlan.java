package com.mark1.tax.planner.invest;

import com.mark1.tax.planner.DataPoint;
import com.mark1.tax.planner.PlannerRules.Scenario;
import com.mark1.tax.planner.portfolio.Portfolio.RiskLevel;

import java.math.BigDecimal;
import java.util.List;

/**
 * A suggested split of {@code amount} across asset classes, with what it could grow to.
 *
 * @param emergencyFirst part of the amount set aside to complete a six-month emergency fund
 * @param equityShareAfter percent of all the user's investments in equity once this is invested
 */
public record InvestmentPlan(
        BigDecimal amount,
        int horizonMonths,
        String goal,
        RiskLevel risk,
        boolean riskAssumed,
        String overallRisk,
        String summary,
        List<String> reasons,
        BigDecimal emergencyFirst,
        List<Allocation> allocation,
        List<Projection> projections,
        Staggered staggered,
        BigDecimal equityShareBefore,
        BigDecimal equityShareAfter,
        List<Alternative> alternatives,
        List<String> warnings,
        List<DataPoint> sources,
        String disclaimer
) {

    /** {@code returns}: yearly percents assumed for the conservative, moderate and optimistic scenarios. */
    public record Allocation(String assetId, String name, BigDecimal percent, BigDecimal amount, String reason,
                             String risk, String liquidity, String tax, String costs, String drawdown,
                             List<BigDecimal> returns) {
    }

    /** {@code afterTax}: value at the end less tax on the gain if everything is sold then. */
    public record Projection(Scenario scenario, BigDecimal yearlyReturn, BigDecimal value, BigDecimal afterTax, BigDecimal gain) {
    }

    /** Equity part invested at once versus moved in over {@code months} from a liquid fund, at moderate returns. */
    public record Staggered(BigDecimal equityAmount, int months, BigDecimal lumpSumValue, BigDecimal staggeredValue, String note) {
    }

    public record Alternative(String title, String description, BigDecimal equityPercent, BigDecimal conservativeValue,
                              BigDecimal moderateValue, BigDecimal optimisticValue) {
    }
}
