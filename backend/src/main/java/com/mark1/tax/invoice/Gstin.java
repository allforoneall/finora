package com.mark1.tax.invoice;

import java.util.regex.Pattern;

public final class Gstin {

    public static final Pattern PATTERN = Pattern.compile("\\b(\\d{2}[A-Z]{5}\\d{4}[A-Z][1-9A-Z]Z[0-9A-Z])\\b");

    private static final String CHARS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";

    private Gstin() {
    }

    /** Format plus the GSTN mod-36 check digit. */
    public static boolean isValid(String gstin) {
        if (gstin == null || !PATTERN.matcher(gstin).matches()) {
            return false;
        }
        int sum = 0;
        for (int i = 0; i < 14; i++) {
            int value = CHARS.indexOf(gstin.charAt(i));
            int product = value * (i % 2 == 0 ? 1 : 2);
            sum += product / 36 + product % 36;
        }
        int check = (36 - sum % 36) % 36;
        return CHARS.charAt(check) == gstin.charAt(14);
    }
}
