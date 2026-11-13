package com.mark1.tax.rules;

public class UnknownTaxYearException extends RuntimeException {

    public UnknownTaxYearException(String year) {
        super("Unknown tax year '" + year + "'. Use fy2023-24, fy2024-25, fy2025-26, or ty2026-27.");
    }
}
