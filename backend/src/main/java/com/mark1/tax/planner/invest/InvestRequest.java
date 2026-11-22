package com.mark1.tax.planner.invest;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.mark1.tax.planner.portfolio.Portfolio.RiskLevel;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** {@code risk} falls back to the portfolio's risk setting, then to moderate. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record InvestRequest(
        @NotNull @Positive @DecimalMax("1000000000") BigDecimal amount,
        @NotNull @Min(1) @Max(480) Integer horizonMonths,
        @Size(max = 80) String goal,
        RiskLevel risk,
        /** The money may be needed at short notice. */
        Boolean needsLiquidity
) {
}
