package com.mark1.tax.planner.ai;

import com.mark1.tax.planner.ai.QuestionParser.Intent;
import com.mark1.tax.planner.invest.InvestmentPlan;
import com.mark1.tax.planner.loan.FundingReport;
import com.mark1.tax.planner.money.MoneyPlan;
import com.mark1.tax.planner.withdraw.WithdrawalPlan;

import java.math.BigDecimal;
import java.util.List;

/**
 * The reply to a typed question. At most one of the plans is set; {@code followUp} names what is missing when none is.
 *
 * @param byModel the answer text was reworded by the language model rather than built from templates
 */
public record AskAnswer(
        String question,
        Intent intent,
        BigDecimal amount,
        Integer months,
        String answer,
        List<String> reasons,
        String followUp,
        WithdrawalPlan withdrawal,
        FundingReport funding,
        InvestmentPlan investment,
        MoneyPlan moneyPlan,
        boolean byModel,
        String disclaimer
) {
}
