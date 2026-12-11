package com.mark1.tax.planner.money;

import com.mark1.tax.planner.PlannerContext;
import com.mark1.tax.planner.PlannerRules;
import com.mark1.tax.planner.loan.LoanMath;
import com.mark1.tax.planner.portfolio.Portfolio;
import com.mark1.tax.planner.portfolio.Portfolio.RiskLevel;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class MoneyPlannerTest {

    private static final String QUESTION = "I need one solution for my investment plan, I have 12L in my account salary of "
            + "150k in hand from which invests 55k in MF which are long short and mid term and gold. Now I need some plan to "
            + "invest my saving amounts and salary to get maximum returns. monthly my spend is 30k";

    private final MoneyPlanner planner = new MoneyPlanner(new PlannerRules());

    private static PlannerContext context() {
        return new PlannerContext(Portfolio.empty(), LocalDate.of(2026, 12, 2), "2026-27", new BigDecimal("30"), true,
                new BigDecimal("125000"), List.of(), List.of());
    }

    @Test
    void readsEachAmountByItsNearestLabel() {
        MoneyProfile p = ProfileReader.read(QUESTION);
        assertThat(p.asksForPlan()).isTrue();
        assertThat(p.savings()).isEqualByComparingTo("1200000");
        assertThat(p.salary()).isEqualByComparingTo("150000");
        assertThat(p.sip()).isEqualByComparingTo("55000");
        assertThat(p.expenses()).isEqualByComparingTo("30000");
        assertThat(p.salaryWasYearly()).isFalse();
        assertThat(p.wantsMaxReturns()).isTrue();
        assertThat(p.mentions()).contains("mutual funds", "gold");
    }

    @Test
    void readsYearlySalariesAgeAndRisk() {
        MoneyProfile p = ProfileReader.read("I am 42, CTC 24 LPA, expenses 60k, savings of 5 lakh, emi 20k. Safe plan please");
        assertThat(p.salary()).isEqualByComparingTo("200000");
        assertThat(p.salaryWasYearly()).isTrue();
        assertThat(p.expenses()).isEqualByComparingTo("60000");
        assertThat(p.savings()).isEqualByComparingTo("500000");
        assertThat(p.emi()).isEqualByComparingTo("20000");
        assertThat(p.age()).isEqualTo(42);
        assertThat(p.risk()).isEqualTo(RiskLevel.LOW);
    }

    @Test
    void readsTheAppSuggestion() {
        MoneyProfile p = ProfileReader.read("Salary 1.5L in hand, spend 30k, SIPs 55k, 12L saved. Plan for me");
        assertThat(p.asksForPlan()).isTrue();
        assertThat(p.salary()).isEqualByComparingTo("150000");
        assertThat(p.expenses()).isEqualByComparingTo("30000");
        assertThat(p.sip()).isEqualByComparingTo("55000");
        assertThat(p.savings()).isEqualByComparingTo("1200000");
    }

    @Test
    void singleCalculationsStayWithTheirPlanners() {
        assertThat(ProfileReader.read("Invest 5 lakh for 5 years").asksForPlan()).isFalse();
        assertThat(ProfileReader.read("I need 3 lakh for 12 months").asksForPlan()).isFalse();
        assertThat(ProfileReader.read("withdraw 50k with least tax").asksForPlan()).isFalse();
    }

    @Test
    void plansTheSampleQuestion() {
        MoneyPlan plan = planner.plan(context(), ProfileReader.read(QUESTION));

        assertThat(plan.headline()).contains("₹3,00,000", "₹12,00,000", "₹9,00,000", "₹55,000", "₹1,00,000", "₹65,000");
        assertThat(plan.cashFlow()).extracting(MoneyPlan.Line::value)
                .containsExactly("₹1,50,000", "₹30,000", "₹55,000", "₹65,000");
        assertThat(plan.savingsSteps()).anyMatch(step -> step.contains("₹1,00,000–₹1,50,000 a month"));
        assertThat(plan.monthlySplit()).extracting(MoneyPlan.Line::label, MoneyPlan.Line::value).containsExactly(
                tuple("Existing SIPs", "₹55,000"),
                tuple("Additional SIPs", "₹45,000"),
                tuple("Buffer", "₹20,000"),
                tuple("Expenses", "₹30,000"));
        assertThat(plan.allocation()).extracting(MoneyPlan.Slice::name)
                .containsExactly("Large cap / index", "Flexi cap", "Mid cap", "Small cap", "Debt", "Gold");
        assertThat(plan.protection().get(1).detail()).contains("₹1.8 crore", "₹2.7 crore");
        assertThat(plan.taxTips()).anyMatch(tip -> tip.contains("₹1,25,000"));
        assertThat(plan.avoid()).anyMatch(a -> a.startsWith("Chasing maximum returns"));
        assertThat(plan.askNext()).anyMatch(a -> a.startsWith("Your age"));
        assertThat(plan.projections()).hasSize(3);
        assertThat(plan.projectionNote()).contains("12%");
    }

    @Test
    void projectionsGrowAtTheRulesRate() {
        BigDecimal monthly = LoanMath.monthlyFromYearly(new BigDecimal("12"));
        BigDecimal flat = LoanMath.growMonthly(new BigDecimal("100000"), monthly, 120);
        BigDecimal stepped = ProjectionAgent.steppedUp(new BigDecimal("100000"), monthly);
        assertThat(flat).isBetween(new BigDecimal("22000000"), new BigDecimal("23000000"));
        assertThat(stepped).isBetween(new BigDecimal("31000000"), new BigDecimal("33000000"));
    }

    @Test
    void asksForSpendingWhenItIsMissing() {
        MoneyProfile p = ProfileReader.read("salary 1.2 lakh in hand and 6L savings, make me an investment plan");
        assertThat(p.asksForPlan()).isTrue();
        assertThat(planner.missing(p, context())).contains("spend");
    }

    @Test
    void overspendingGetsNoNewSips() {
        MoneyPlan plan = planner.plan(context(), ProfileReader.read("salary 60k in hand, spend 50k, sip 15k, savings 1 lakh"));
        assertThat(plan.cashFlow()).last().extracting(MoneyPlan.Line::label).isEqualTo("Short each month");
        assertThat(plan.monthlySplit()).noneMatch(l -> l.label().contains("SIPs") && !l.label().startsWith("Existing"));
        assertThat(plan.headline()).contains("freeing up cash");
    }
}
