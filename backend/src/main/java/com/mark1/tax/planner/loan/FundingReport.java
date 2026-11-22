package com.mark1.tax.planner.loan;

import com.mark1.tax.planner.DataPoint;
import com.mark1.tax.planner.withdraw.WithdrawalPlan;

import java.math.BigDecimal;
import java.util.List;

/**
 * Every realistic way to raise {@code amount}, compared over {@code tenureMonths}.
 *
 * @param cautiousReturnPercent  yearly portfolio return the ranking assumes
 * @param moderateReturnPercent  yearly portfolio return shown alongside
 */
public record FundingReport(
        BigDecimal amount,
        String purpose,
        int tenureMonths,
        BigDecimal cautiousReturnPercent,
        BigDecimal moderateReturnPercent,
        String recommended,
        String summary,
        List<String> reasons,
        List<Option> options,
        List<String> warnings,
        List<DataPoint> sources,
        String disclaimer
) {

    public enum Kind { PERSONAL_LOAN, LOAN_AGAINST_FUNDS, LOAN_AGAINST_SHARES, SELL_FUNDS, SELL_STOCKS, COMBINATION }

    public enum Risk { LOW, MEDIUM, HIGH }

    /**
     * @param costToday            extra cost beyond the money itself, in today's rupees, at the cautious return;
     *                             negative when keeping investments is expected to earn more than the loan costs
     * @param costTodayModerate    the same at the moderate return
     * @param totalPaid            interest, fees, tax, exit loads and charges, without any return assumption
     * @param marginCallFallPercent how far pledged investments can fall before the lender asks for more collateral
     * @param portfolioAtEnd       portfolio value at the end of the period at the moderate return
     * @param growthGivenUp        moderate growth lost on what is sold
     */
    public record Option(
            String id,
            Kind kind,
            String title,
            boolean available,
            String unavailableReason,
            BigDecimal amountReceived,
            BigDecimal borrowed,
            BigDecimal ratePercent,
            boolean rateAssumed,
            BigDecimal interest,
            BigDecimal tax,
            BigDecimal fees,
            BigDecimal transactionCosts,
            BigDecimal emi,
            BigDecimal collateral,
            BigDecimal marginCallFallPercent,
            Risk risk,
            String riskNote,
            BigDecimal soldValue,
            BigDecimal growthGivenUp,
            BigDecimal portfolioAtEnd,
            BigDecimal totalPaid,
            BigDecimal costToday,
            BigDecimal costTodayModerate,
            List<Part> parts,
            List<WithdrawalPlan.Leg> sales,
            List<String> notes
    ) {
    }

    /** One source of money within an option, e.g. ₹2 lakh from a fund redemption. */
    public record Part(String label, BigDecimal amount) {
    }
}
