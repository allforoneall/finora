package com.mark1.tax.planner;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Where a figure the planner used came from, how old it is, and whether that is still current enough. */
public record DataPoint(String label, String value, String source, LocalDate asOf, Freshness freshness) {

    public enum Freshness { CURRENT, AGEING, OUTDATED, UNKNOWN }

    /** Market prices: current for 3 days, ageing up to a month. */
    public static DataPoint price(String label, String value, String source, LocalDate asOf, LocalDate today) {
        return new DataPoint(label, value, source, asOf, age(asOf, today, 3, 30));
    }

    /** Rules and assumptions: current for 6 months after review, ageing up to a year. */
    public static DataPoint reference(String label, String value, String source, LocalDate asOf, LocalDate today) {
        return new DataPoint(label, value, source, asOf, age(asOf, today, 183, 366));
    }

    private static Freshness age(LocalDate asOf, LocalDate today, long currentDays, long ageingDays) {
        if (asOf == null) {
            return Freshness.UNKNOWN;
        }
        long days = ChronoUnit.DAYS.between(asOf, today);
        return days <= currentDays ? Freshness.CURRENT : days <= ageingDays ? Freshness.AGEING : Freshness.OUTDATED;
    }
}
