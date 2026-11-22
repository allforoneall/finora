package com.mark1.tax.form16;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Recognises PDFs people upload instead of a Form 16, so they get advice on what to do rather than a parse failure. */
final class Form16Document {

    static final String FORM_130_UNREAD = "This is Form 130, the salary TDS certificate under the Income-tax Act, 2025,"
            + " but none of its salary or tax figures could be read. Enter your gross salary, deductions and TDS in Income instead.";
    static final String FORM_130_NOTE = "This is Form 130, which replaces Form 16 from Tax Year 2026-27. Its salary"
            + " computation is in Part C (Annexure-I) and was read by its printed labels, so check the figures against it.";

    private static final Pattern FORM_16 = Pattern.compile("(?i)form\\s*(?:no\\.?\\s*)?16(?![\\dA-Za-z])");
    private static final Pattern FORM_130 = Pattern.compile("(?i)form\\s*(?:no\\.?\\s*)?130(?!\\d)");
    /** Part B labels fixed by Rule 31; payslips and statements do not carry two of these. */
    private static final List<String> PART_B_LABELS = List.of(
            "17(1)", "16(ia)", "standard deduction", "gross total income", "chapter vi-a", "chapter via",
            "income chargeable under the head", "total taxable income");

    private Form16Document() {
    }

    /** Form 130 under the Income-tax Act, 2025, the successor to Form 16 from Tax Year 2026-27. */
    static boolean isForm130(String text) {
        return FORM_130.matcher(text).find();
    }

    static void requireForm16(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        long labels = PART_B_LABELS.stream().filter(lower::contains).count();
        if (FORM_16.matcher(text).find() || labels >= 2) {
            return;
        }
        throw new Form16ParseException(advice(lower));
    }

    private static String advice(String lower) {
        if (lower.contains("form 16a") || lower.contains("form no. 16a") || lower.contains("form no.16a")) {
            return "This is Form 16A, the TDS certificate for income other than salary, such as bank interest, rent or fees."
                    + " Add that income under Income as other income, and upload the Form 16 from your employer here.";
        }
        if (lower.contains("form 16b") || lower.contains("form no. 16b") || lower.contains("form 16c") || lower.contains("form no. 16c")) {
            return "This is a TDS certificate for a property purchase or rent (Form 16B or 16C), not for salary."
                    + " Upload the Form 16 from your employer here.";
        }
        if (lower.contains("annual information statement") || lower.contains("taxpayer information summary")) {
            return "This is your Annual Information Statement (AIS or TIS). It lists income reported against your PAN but not"
                    + " your salary breakup. Upload the Form 16 from your employer, or enter your salary in Income and"
                    + " use this statement to check your TDS.";
        }
        if (lower.contains("26as") || lower.contains("annual tax statement")) {
            return "This is Form 26AS. It shows the TDS credited to your PAN but not your salary breakup. Upload the Form 16"
                    + " from your employer, or enter your salary in Income and take the TDS total from this statement.";
        }
        if (lower.contains("acknowledgement") && lower.contains("income tax return") || lower.contains("itr-v")) {
            return "This is an income tax return acknowledgement, not a Form 16. Upload the Form 16 from your employer.";
        }
        if (lower.contains("payslip") || lower.contains("pay slip") || lower.contains("salary slip")
                || lower.contains("net pay") || lower.contains("take home")) {
            return "This looks like a monthly payslip. Form 16 covers the whole year and comes from your employer in June."
                    + " Until you have it, enter your yearly salary and deductions in Income.";
        }
        if (lower.contains("12ba")) {
            return "This is Form 12BA, the statement of perquisites, on its own. Upload the full Form 16 with Part B,"
                    + " which has your salary and tax.";
        }
        return "This PDF does not look like a Form 16. Form 16 is the yearly TDS certificate from your employer: Part A"
                + " from TRACES and Part B with your salary breakup. If you don't have it, enter your salary in Income.";
    }
}
