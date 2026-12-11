package com.mark1.tax.planner.money;

import com.mark1.tax.planner.portfolio.Portfolio.RiskLevel;

import java.math.BigDecimal;

/**
 * The figures every agent works from: the question's numbers, falling back to the saved profile. Amounts are monthly
 * except {@code savings} and {@code emergencyHeld}.
 *
 * @param emergencyHeld emergency fund already set aside, from the saved profile
 * @param riskStated    risk said in the question; {@code savedRisk} is the profile's setting
 */
record Situation(
        MoneyProfile profile,
        BigDecimal salary,
        BigDecimal expenses,
        BigDecimal sip,
        BigDecimal emi,
        BigDecimal savings,
        BigDecimal emergencyHeld,
        Integer age,
        RiskLevel riskStated,
        RiskLevel savedRisk,
        int equityFundsHeld
) {

    /** Salary left after spending, SIPs and EMIs; negative when they add up to more than the salary. */
    BigDecimal surplus() {
        return salary.subtract(expenses).subtract(sip).subtract(emi);
    }
}
