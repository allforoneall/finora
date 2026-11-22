package com.mark1.tax.planner.loan;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Rates and fees left out use the assumptions in planner-rules.yaml, and the answer says so. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FundingRequest(
        @NotNull @Positive @DecimalMax("1000000000") BigDecimal amount,
        @Size(max = 80) String purpose,
        @NotNull @Min(3) @Max(84) Integer tenureMonths,
        @PositiveOrZero @DecimalMax("40") BigDecimal personalLoanRate,
        @PositiveOrZero @DecimalMax("10") BigDecimal personalLoanFeePercent,
        @PositiveOrZero @DecimalMax("40") BigDecimal fundLoanRate,
        @PositiveOrZero @DecimalMax("40") BigDecimal shareLoanRate
) {
}
