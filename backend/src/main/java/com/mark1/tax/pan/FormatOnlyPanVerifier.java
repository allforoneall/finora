package com.mark1.tax.pan;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Optional;

/** Used until a verification provider is configured with {@code mark1.pan.verifier}. */
@Component
@ConditionalOnProperty(prefix = "mark1.pan", name = "verifier", havingValue = "format", matchIfMissing = true)
class FormatOnlyPanVerifier implements PanVerifier {

    @Override
    public String name() {
        return "format";
    }

    @Override
    public Optional<Match> verify(String pan, String name, LocalDate dateOfBirth) {
        return Optional.empty();
    }
}
