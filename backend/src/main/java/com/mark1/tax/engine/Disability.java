package com.mark1.tax.engine;

/** Certified disability of the taxpayer (section 80U) or a dependant (section 80DD). */
public enum Disability {
    NONE,
    /** 40% or more. */
    DISABLED,
    /** 80% or more. */
    SEVERE
}
