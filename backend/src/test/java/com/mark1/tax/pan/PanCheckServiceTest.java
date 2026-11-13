package com.mark1.tax.pan;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PanCheckServiceTest {

    private static final LocalDate DOB = LocalDate.of(1990, 5, 20);

    @Test
    void individualPanPassesTheFormatCheck() {
        PanCheckService service = new PanCheckService(new FormatOnlyPanVerifier());

        assertThat(service.check("ABCPK1234F", "Ravi Kumar", DOB)).isEqualTo(PanCheck.FORMAT_ONLY);
    }

    @Test
    void nonIndividualAndMalformedPansAreRejected() {
        PanCheckService service = new PanCheckService(new FormatOnlyPanVerifier());

        assertThatThrownBy(() -> service.check("ABCHK1234F", "Ravi Kumar", DOB))
                .isInstanceOf(PanCheckService.PanRejectedException.class)
                .hasMessageContaining("Hindu undivided family");
        assertThatThrownBy(() -> service.check("ABCDE1234F", "Ravi Kumar", DOB))
                .isInstanceOf(PanCheckService.PanRejectedException.class)
                .hasMessage("This is not a valid PAN. Its 4th letter is P for a person.");
        assertThatThrownBy(() -> service.check("ABCP1234FK", "Ravi Kumar", DOB))
                .isInstanceOf(PanCheckService.PanRejectedException.class);
    }

    @Test
    void providerResultsDecideVerification() {
        assertThat(service(new PanVerifier.Match(true, true, true)).check("ABCPK1234F", "Ravi Kumar", DOB))
                .isEqualTo(PanCheck.VERIFIED);
        assertThatThrownBy(() -> service(new PanVerifier.Match(true, false, true)).check("ABCPK1234F", "Ravi Kumar", DOB))
                .hasMessageContaining("name does not match");
        assertThatThrownBy(() -> service(new PanVerifier.Match(true, true, false)).check("ABCPK1234F", "Ravi Kumar", DOB))
                .hasMessageContaining("date of birth does not match");
        assertThatThrownBy(() -> service(new PanVerifier.Match(false, true, true)).check("ABCPK1234F", "Ravi Kumar", DOB))
                .hasMessageContaining("not active");
    }

    @Test
    void anUnavailableProviderLeavesThePanUnchecked() {
        PanCheckService service = new PanCheckService(new StubVerifier(null));

        assertThat(service.check("ABCPK1234F", "Ravi Kumar", DOB)).isEqualTo(PanCheck.UNCHECKED);
    }

    private static PanCheckService service(PanVerifier.Match match) {
        return new PanCheckService(new StubVerifier(match));
    }

    private record StubVerifier(PanVerifier.Match match) implements PanVerifier {
        @Override
        public String name() {
            return "stub";
        }

        @Override
        public Optional<Match> verify(String pan, String name, LocalDate dateOfBirth) {
            if (match == null) {
                throw new UnavailableException("down", null);
            }
            return Optional.of(match);
        }
    }
}
