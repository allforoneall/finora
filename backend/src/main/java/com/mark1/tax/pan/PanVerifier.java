package com.mark1.tax.pan;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Confirms a PAN, name and date of birth against Income Tax records, through Protean or a licensed KYC provider.
 * Providers only answer whether the details match; they never return the holder's details.
 */
public interface PanVerifier {

    /** Shown to admins as the source of a check, e.g. "format" or "protean". */
    String name();

    /**
     * @return empty when this verifier cannot reach Income Tax records and only the format was checked
     * @throws UnavailableException when the provider is down; the KYC is saved unconfirmed
     */
    Optional<Match> verify(String pan, String name, LocalDate dateOfBirth);

    record Match(boolean active, boolean nameMatches, boolean dateOfBirthMatches) {
    }

    class UnavailableException extends RuntimeException {
        public UnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
