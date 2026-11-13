package com.mark1.tax.pan;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class PanCheckService {

    private static final Logger log = LoggerFactory.getLogger(PanCheckService.class);
    private static final Pattern FORMAT = Pattern.compile("[A-Z]{5}\\d{4}[A-Z]");

    /** The 4th character of a PAN is the holder type. */
    private static final Map<Character, String> NON_INDIVIDUAL_HOLDERS = Map.of(
            'A', "an association of persons",
            'B', "a body of individuals",
            'C', "a company",
            'F', "a firm or LLP",
            'G', "a government body",
            'H', "a Hindu undivided family",
            'J', "an artificial juridical person",
            'L', "a local authority",
            'T', "a trust");

    private final PanVerifier verifier;

    public PanCheckService(PanVerifier verifier) {
        this.verifier = verifier;
    }

    public static String normalise(String pan) {
        return pan.trim().toUpperCase(Locale.ROOT);
    }

    /**
     * Checks a normalised PAN that belongs to the person submitting it.
     *
     * @throws PanRejectedException when the PAN is not an individual's or does not match Income Tax records
     */
    public PanCheck check(String pan, String name, LocalDate dateOfBirth) {
        if (!FORMAT.matcher(pan).matches()) {
            throw new PanRejectedException("A PAN has 5 letters, 4 digits and a letter, like ABCPK1234F.");
        }
        char holder = pan.charAt(3);
        if (holder != 'P') {
            String type = NON_INDIVIDUAL_HOLDERS.get(holder);
            throw new PanRejectedException(type == null
                    ? "This is not a valid PAN. Its 4th letter is P for a person."
                    : "This PAN belongs to " + type + ". Enter your personal PAN; its 4th letter is P.");
        }

        Optional<PanVerifier.Match> match;
        try {
            match = verifier.verify(pan, name, dateOfBirth);
        } catch (PanVerifier.UnavailableException exception) {
            log.warn("PAN verifier {} is unavailable; saving the KYC unconfirmed.", verifier.name(), exception);
            return PanCheck.UNCHECKED;
        }
        if (match.isEmpty()) {
            return PanCheck.FORMAT_ONLY;
        }
        PanVerifier.Match result = match.get();
        if (!result.active()) {
            throw new PanRejectedException("Income Tax records show this PAN as not active.");
        }
        if (!result.nameMatches()) {
            throw new PanRejectedException("The name does not match Income Tax records for this PAN. Enter it as printed on your PAN card.");
        }
        if (!result.dateOfBirthMatches()) {
            throw new PanRejectedException("The date of birth does not match Income Tax records for this PAN.");
        }
        return PanCheck.VERIFIED;
    }

    public static class PanRejectedException extends RuntimeException {
        public PanRejectedException(String message) {
            super(message);
        }
    }
}
