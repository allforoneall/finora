package com.mark1.tax.form16;

/**
 * How an uploaded Form 16 was read. Case 1 is the TRACES layout and Case 2 the AFCAO layout, each with its own
 * reader. Case 3 is any other layout, read by its printed labels. Case 4 onwards are layouts learned from Case 3
 * uploads (see {@link LearnedFormat}), each read with the exact captions that layout prints.
 */
public final class Form16Case {

    public static final String CASE_1 = "CASE_1";
    public static final String CASE_2 = "CASE_2";
    public static final String CASE_3 = "CASE_3";
    /** The number given to the first learned layout. */
    public static final int FIRST_LEARNED = 4;

    private Form16Case() {
    }

    public static String of(int number) {
        return "CASE_" + number;
    }

    static String forLayout(String layout) {
        if (ExtractedForm16.LAYOUT_TRACES.equals(layout)) {
            return CASE_1;
        }
        if (ExtractedForm16.LAYOUT_AFCAO.equals(layout)) {
            return CASE_2;
        }
        return CASE_3;
    }
}
