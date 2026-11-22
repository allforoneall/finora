package com.mark1.tax.planner.tax;

/** How a gain is taxed. */
public enum GainBucket {
    /** Listed equity held a year or less: flat rate (section 111A). */
    EQUITY_SHORT,
    /** Listed equity held over a year: flat rate above the yearly exemption (section 112A). */
    EQUITY_LONG,
    /** Other assets held long enough: flat rate, no exemption (section 112). */
    OTHER_LONG,
    /** Added to income and taxed at the slab rate: short-term non-equity, and debt funds bought from April 2023. */
    SLAB;

    public boolean longTerm() {
        return this == EQUITY_LONG || this == OTHER_LONG;
    }
}
