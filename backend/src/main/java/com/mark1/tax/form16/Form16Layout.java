package com.mark1.tax.form16;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

/**
 * Groups Form 16s by layout using only which standard labels appear and in what order,
 * so the fingerprint carries no names, PAN, or amounts.
 */
public final class Form16Layout {

    private static final List<String> MARKERS = List.of(
            "part a", "part b", "whether opting out", "section 17(1)", "section 17(2)", "section 17(3)",
            "other employer", "section 10(5)", "section 10(13a)", "section 16(ia)", "section 16(ii)",
            "section 16(iii)", "house property", "other sources", "chapter vi-a", "80c", "80ccc",
            "80ccd (1)", "80ccd (1b)", "80ccd (2)", "80d", "80e", "80g", "80tta", "87a", "surcharge",
            "cess", "relief under section 89", "form no.12ba", "form no. 12ba", "annexure", "form 130");

    private Form16Layout() {
    }

    public static String fingerprint(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        StringBuilder shape = new StringBuilder();
        for (String marker : MARKERS) {
            int at = lower.indexOf(marker);
            shape.append(marker).append('=').append(at < 0 ? -1 : at * 20 / Math.max(1, lower.length())).append(';');
        }
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(shape.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 8);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
