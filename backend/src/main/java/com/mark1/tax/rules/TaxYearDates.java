package com.mark1.tax.rules;

import java.time.LocalDate;

public final class TaxYearDates {

    private TaxYearDates() {
    }

    /** "fy2024-25" or "ty2026-27" → 1 April of the first year. */
    public static LocalDate start(String yearId) {
        int first = Integer.parseInt(yearId.substring(2, 6));
        return LocalDate.of(first, 4, 1);
    }

    public static LocalDate end(String yearId) {
        return start(yearId).plusYears(1).minusDays(1);
    }

    public static boolean contains(String yearId, LocalDate date) {
        return !date.isBefore(start(yearId)) && !date.isAfter(end(yearId));
    }
}
