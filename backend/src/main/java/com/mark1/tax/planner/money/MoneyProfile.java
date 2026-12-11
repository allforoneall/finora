package com.mark1.tax.planner.money;

import com.mark1.tax.planner.portfolio.Portfolio.RiskLevel;

import java.math.BigDecimal;
import java.util.List;

/**
 * What a free-text money question says about the person. Every amount is monthly except {@code savings}; null means the
 * question didn't mention it.
 *
 * @param salaryWasYearly the salary was given per year (CTC or LPA) and divided by 12, so it is before tax
 * @param risk            risk appetite stated in words such as "safe" or "aggressive"
 * @param mentions        investments the question names, such as "mutual funds" or "gold"
 * @param asksForPlan     the question asks for an overall plan rather than one calculation
 */
public record MoneyProfile(
        BigDecimal salary,
        boolean salaryWasYearly,
        BigDecimal expenses,
        BigDecimal sip,
        BigDecimal emi,
        BigDecimal savings,
        Integer age,
        RiskLevel risk,
        boolean wantsMaxReturns,
        List<String> mentions,
        boolean asksForPlan
) {
}
