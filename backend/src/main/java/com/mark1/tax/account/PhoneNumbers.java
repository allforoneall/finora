package com.mark1.tax.account;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Mobile numbers are stored as an ISO country code plus the national number. Only India is accepted today; to accept
 * another country, add it to {@link #SUPPORTED}.
 */
public final class PhoneNumbers {

    public static final String DEFAULT_COUNTRY = "IN";

    private static final Map<String, Country> SUPPORTED = Map.of(
            "IN", new Country("IN", "91", "0", Pattern.compile("[6-9]\\d{9}"), "a 10-digit Indian mobile number"));

    private static final Pattern SEPARATORS = Pattern.compile("[\\s().-]");

    private PhoneNumbers() {
    }

    public record Phone(String country, String number) {
        public String e164() {
            return "+" + SUPPORTED.get(country).dialCode() + number;
        }
    }

    private record Country(String iso, String dialCode, String trunkPrefix, Pattern mobile, String description) {
    }

    /** Accepts {@code 98765 43210}, {@code 09876543210}, {@code 919876543210} or {@code +91 98765-43210}. */
    public static Phone parse(String country, String raw) {
        if (raw == null || raw.isBlank()) {
            throw new InvalidPhoneException("Enter a mobile number.");
        }
        String digits = SEPARATORS.matcher(raw.trim()).replaceAll("");
        Country target = country == null || country.isBlank() ? null : SUPPORTED.get(country.trim().toUpperCase(Locale.ROOT));
        if (country != null && !country.isBlank() && target == null) {
            throw new InvalidPhoneException("Mobile numbers from " + country.trim() + " are not supported yet. Use an Indian (+91) number.");
        }
        if (digits.startsWith("+") || digits.startsWith("00")) {
            String international = digits.startsWith("+") ? digits.substring(1) : digits.substring(2);
            Country dialled = SUPPORTED.values().stream().filter(c -> international.startsWith(c.dialCode())).findFirst()
                    .orElseThrow(() -> new InvalidPhoneException("Only Indian (+91) mobile numbers are supported right now."));
            if (target != null && target != dialled) {
                throw new InvalidPhoneException("The country code of the mobile number does not match the selected country.");
            }
            return national(dialled, international.substring(dialled.dialCode().length()));
        }
        Country chosen = target == null ? SUPPORTED.get(DEFAULT_COUNTRY) : target;
        if (!chosen.mobile().matcher(digits).matches()) {
            if (digits.startsWith(chosen.trunkPrefix())) {
                digits = digits.substring(chosen.trunkPrefix().length());
            } else if (digits.startsWith(chosen.dialCode())) {
                digits = digits.substring(chosen.dialCode().length());
            }
        }
        return national(chosen, digits);
    }

    private static Phone national(Country country, String digits) {
        if (!country.mobile().matcher(digits).matches()) {
            throw new InvalidPhoneException("Mobile number must be " + country.description() + ".");
        }
        return new Phone(country.iso(), digits);
    }

    public static class InvalidPhoneException extends RuntimeException {
        public InvalidPhoneException(String message) {
            super(message);
        }
    }
}
