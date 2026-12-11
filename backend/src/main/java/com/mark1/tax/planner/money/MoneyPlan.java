package com.mark1.tax.planner.money;

import java.util.List;

/**
 * A whole-picture plan for salary, savings and SIPs, one section per agent. Values are display text because several are
 * ranges ("₹1,00,000–₹1,50,000 a month").
 *
 * @param headline       the core plan in two or three sentences
 * @param understood     how each figure in the question was read, so the user can spot a misread
 * @param cashFlow       where the monthly salary goes today
 * @param protection     emergency fund and insurance, done before investing more
 * @param savingsSteps   what to do with money already saved
 * @param monthlySplit   how the salary should be split from now on
 * @param allocationFor  who the target mix is for, including any assumed age or horizon
 * @param projections    illustrative future values; see {@code projectionNote}
 * @param askNext        details that would make the plan more specific
 */
public record MoneyPlan(
        String headline,
        String caveat,
        List<String> understood,
        List<Line> cashFlow,
        List<Point> protection,
        List<String> savingsSteps,
        List<Line> monthlySplit,
        String stepUp,
        String allocationFor,
        List<Slice> allocation,
        List<String> allocationNotes,
        List<String> taxTips,
        List<Line> projections,
        String projectionNote,
        List<String> avoid,
        List<String> askNext
) {

    /** @param share part of the monthly salary from 0 to 1, when the line is a slice of it */
    public record Line(String label, String value, String hint, Double share) {
    }

    public record Point(String title, String detail) {
    }

    /** A target share of the portfolio, as a percent range. */
    public record Slice(String name, int minPercent, int maxPercent, String holdAs) {
    }
}
