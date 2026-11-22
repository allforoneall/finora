package com.mark1.tax.form16;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Printed captions such as "7. Gross total income", reduced to a form that is the same on every copy of a layout:
 * lower case, amounts and row numbers removed, spaces collapsed. Captions that could carry personal data are dropped.
 */
public final class Captions {

    private static final int MAX_LENGTH = 160;
    private static final Pattern PAN_OR_TAN = Pattern.compile("(?i)\\b[a-z]{4,5}\\d{4,5}[a-z]\\b");
    private static final Pattern LONG_NUMBER = Pattern.compile("\\d{5,}");
    private static final Pattern EMAIL = Pattern.compile("@\\S*\\.");
    private static final Pattern CURRENCY = Pattern.compile("(?i)\\u20B9|\\brs\\.?(?=\\s|$)|\\binr\\b");

    private Captions() {
    }

    public static String normalise(String line) {
        String text = GenericForm16Reader.AMOUNT.matcher(line).replaceAll(" ");
        text = CURRENCY.matcher(text).replaceAll(" ");
        text = text.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        return text.replaceAll("^[.)\\-:\\s]+", "").replaceAll("[.:\\-\\s]+$", "");
    }

    /** The normalised caption, or null when it is empty, too long, or holds a PAN, TAN, email or long number. */
    static String safe(String line) {
        String caption = normalise(line);
        if (caption.length() < 3 || caption.length() > MAX_LENGTH || PAN_OR_TAN.matcher(caption).find()
                || LONG_NUMBER.matcher(caption).find() || EMAIL.matcher(caption).find()) {
            return null;
        }
        return caption;
    }

    /** Identical for every PDF whose figures sit under the same captions. */
    public static String signature(Map<String, String> captions) {
        StringBuilder shape = new StringBuilder();
        new TreeMap<>(captions).forEach((key, caption) -> shape.append(key).append('=').append(caption).append('\n'));
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(shape.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 16);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
