package com.mark1.tax.pan;

/** How far a saved PAN has been checked. */
public enum PanCheck {
    /** PAN, name and date of birth match Income Tax records. */
    VERIFIED,
    /** The PAN is well formed and belongs to an individual; it was not checked against Income Tax records. */
    FORMAT_ONLY,
    /** The verification provider was unavailable when the KYC was saved. */
    UNCHECKED
}
