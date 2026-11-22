package com.mark1.tax.otp;

import com.mark1.tax.account.PiiCipher;
import com.mark1.tax.security.TooManyRequestsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/**
 * Six-digit codes valid for 10 minutes and 5 guesses. A user gets at most one code a minute and 5 an hour per purpose,
 * and a new code cancels the previous one.
 */
@Service
public class OtpService {

    static final Duration VALIDITY = Duration.ofMinutes(10);
    static final Duration RESEND_AFTER = Duration.ofSeconds(60);
    static final int MAX_PER_HOUR = 5;
    static final int MAX_ATTEMPTS = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final OneTimeCodeRepository codes;
    private final OtpDelivery delivery;
    private final PiiCipher cipher;

    public OtpService(OneTimeCodeRepository codes, OtpDelivery delivery, PiiCipher cipher) {
        this.codes = codes;
        this.delivery = delivery;
        this.cipher = cipher;
    }

    public boolean available(OtpChannel channel) {
        return delivery.available(channel);
    }

    /** @param destination an email address or an E.164 phone number, matching {@code channel} */
    @Transactional
    public void issue(Long userId, OtpPurpose purpose, OtpChannel channel, String destination) {
        if (!delivery.available(channel)) {
            throw new ChannelUnavailableException(channel);
        }
        Instant now = Instant.now();
        List<OneTimeCode> lastHour = codes.findByUserIdAndPurposeAndCreatedAtAfter(userId, purpose, now.minus(Duration.ofHours(1)));
        Instant latest = lastHour.stream().map(OneTimeCode::getCreatedAt).max(Comparator.naturalOrder()).orElse(Instant.MIN);
        if (latest.plus(RESEND_AFTER).isAfter(now)) {
            throw new TooManyRequestsException("A code was sent less than a minute ago. Wait before asking for another.",
                    Duration.between(now, latest.plus(RESEND_AFTER)));
        }
        if (lastHour.size() >= MAX_PER_HOUR) {
            Instant oldest = lastHour.stream().map(OneTimeCode::getCreatedAt).min(Comparator.naturalOrder()).orElse(now);
            throw new TooManyRequestsException("Too many codes were requested. Try again later.",
                    Duration.between(now, oldest.plus(Duration.ofHours(1))));
        }
        lastHour.forEach(code -> code.close(now));
        codes.deleteCreatedBefore(now.minus(Duration.ofDays(1)));

        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        codes.save(new OneTimeCode(userId, purpose, channel, hash(userId, purpose, destination, code), now, now.plus(VALIDITY)));
        delivery.send(channel, destination, purpose, code, VALIDITY.toMinutes());
    }

    /**
     * Uses up the code and returns the channel it was sent through. The code only matches while the user's
     * destination for that channel is the one it was sent to.
     */
    @Transactional(noRollbackFor = InvalidCodeException.class)
    public OtpChannel verify(Long userId, OtpPurpose purpose, String code, Function<OtpChannel, String> destinationOf) {
        Instant now = Instant.now();
        OneTimeCode stored = codes.findFirstByUserIdAndPurposeOrderByCreatedAtDesc(userId, purpose)
                .filter(candidate -> candidate.isActive(now))
                .orElseThrow(InvalidCodeException::new);
        stored.recordAttempt();
        String destination = destinationOf.apply(stored.getChannel());
        boolean matches = code != null && destination != null && MessageDigest.isEqual(
                hash(userId, purpose, destination, code.trim()).getBytes(StandardCharsets.US_ASCII),
                stored.getCodeHash().getBytes(StandardCharsets.US_ASCII));
        if (!matches) {
            if (stored.getAttempts() >= MAX_ATTEMPTS) {
                stored.close(now);
            }
            throw new InvalidCodeException();
        }
        stored.close(now);
        return stored.getChannel();
    }

    private String hash(Long userId, OtpPurpose purpose, String destination, String code) {
        return Base64.getEncoder().encodeToString(cipher.mac("otp:" + userId + ":" + purpose + ":" + destination + ":" + code));
    }

    public static class InvalidCodeException extends RuntimeException {
        public InvalidCodeException() {
            super("The code is wrong or has expired. Ask for a new code.");
        }
    }

    public static class ChannelUnavailableException extends RuntimeException {
        public ChannelUnavailableException(OtpChannel channel) {
            super(channel == OtpChannel.SMS
                    ? "Codes by SMS are not available yet. Use email instead."
                    : "Email is not set up on the server yet. Try again later.");
        }
    }
}
