package com.mark1.tax.account;

import com.mark1.tax.otp.OtpChannel;
import com.mark1.tax.otp.OtpPurpose;
import com.mark1.tax.otp.OtpService;
import com.mark1.tax.pan.PanCheck;
import com.mark1.tax.pan.PanCheckService;
import com.mark1.tax.security.TooManyRequestsException;
import com.mark1.tax.training.Form16TrainingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
public class AccountService {

    static final int MAX_FAILED_LOGINS = 5;
    static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);
    private static final Logger audit = LoggerFactory.getLogger("mark1.audit");

    private final AppUserRepository users;
    private final PasswordEncoder passwords;
    private final PiiCipher cipher;
    private final Form16TrainingRepository trainingCopies;
    private final PanCheckService panChecks;
    private final OtpService otp;
    private final String dummyHash;

    public AccountService(AppUserRepository users, PasswordEncoder passwords, PiiCipher cipher,
                          Form16TrainingRepository trainingCopies, PanCheckService panChecks, OtpService otp) {
        this.users = users;
        this.passwords = passwords;
        this.cipher = cipher;
        this.trainingCopies = trainingCopies;
        this.panChecks = panChecks;
        this.otp = otp;
        this.dummyHash = passwords.encode("timing-equaliser");
    }

    @Transactional
    public AppUser register(String username, String password, String name, String email, String phoneCountry, String phone) {
        String login = normalise(username);
        String mail = normalise(email);
        PhoneNumbers.Phone mobile = PhoneNumbers.parse(phoneCountry, phone);
        PasswordPolicy.check(password, login, mail);
        if (users.existsByUsername(login)) {
            throw new AccountTakenException("This username is already taken.");
        }
        if (users.existsByEmail(mail)) {
            throw new AccountTakenException("An account with this email already exists.");
        }
        AppUser user = users.save(new AppUser(login, mail, name.trim(), passwords.encode(password), mobile));
        audit.info("user {} registered", user.getId());
        return user;
    }

    /** {@code identifier} is the username or the email address. */
    @Transactional(noRollbackFor = {BadLoginException.class, TooManyRequestsException.class})
    public AppUser login(String identifier, String password) {
        AppUser user = find(identifier).orElse(null);
        Instant now = Instant.now();
        if (user != null && user.isLocked(now)) {
            audit.info("login refused for locked user {}", user.getId());
            throw locked(user.getLockedUntil(), now);
        }
        String hash = user == null ? dummyHash : user.getPasswordHash();
        boolean matches = passwords.matches(password, hash);
        if (user == null || !matches) {
            if (user != null && user.recordFailedLogin(MAX_FAILED_LOGINS, LOCK_DURATION, now)) {
                audit.warn("user {} locked for {} after {} failed logins", user.getId(), LOCK_DURATION, MAX_FAILED_LOGINS);
                throw locked(user.getLockedUntil(), now);
            }
            throw new BadLoginException();
        }
        user.recordSuccessfulLogin();
        return user;
    }

    @Transactional
    public AppUser changePassword(Long id, String currentPassword, String newPassword) {
        AppUser user = require(id);
        if (!passwords.matches(currentPassword, user.getPasswordHash())) {
            throw new WrongPasswordException();
        }
        PasswordPolicy.check(newPassword, user.getUsername(), user.getEmail());
        if (passwords.matches(newPassword, user.getPasswordHash())) {
            throw new PasswordPolicy.WeakPasswordException("The new password must be different from the current one.");
        }
        user.changePassword(passwords.encode(newPassword));
        audit.info("user {} changed their password", id);
        return user;
    }

    /**
     * Sends a reset code if the account exists and has a destination for the channel. Says nothing either way, so the
     * endpoint cannot be used to find out who has an account.
     */
    public void requestPasswordReset(String identifier, OtpChannel channel) {
        if (!otp.available(channel)) {
            throw new OtpService.ChannelUnavailableException(channel);
        }
        AppUser user = find(identifier).orElse(null);
        String destination = user == null ? null : destination(user, channel);
        if (destination == null) {
            return;
        }
        try {
            otp.issue(user.getId(), OtpPurpose.PASSWORD_RESET, channel, destination);
            audit.info("password reset code sent to user {} by {}", user.getId(), channel);
        } catch (TooManyRequestsException exception) {
            audit.info("password reset code for user {} not sent: {}", user.getId(), exception.getMessage());
        }
    }

    @Transactional(noRollbackFor = OtpService.InvalidCodeException.class)
    public void resetPassword(String identifier, String code, String newPassword) {
        PasswordPolicy.check(newPassword, null, null);
        AppUser user = find(identifier).orElseThrow(OtpService.InvalidCodeException::new);
        PasswordPolicy.check(newPassword, user.getUsername(), user.getEmail());
        OtpChannel channel = otp.verify(user.getId(), OtpPurpose.PASSWORD_RESET, code, c -> destination(user, c));
        user.changePassword(passwords.encode(newPassword));
        if (channel == OtpChannel.EMAIL) {
            user.markEmailVerified();
        } else {
            user.markPhoneVerified();
        }
        audit.info("user {} reset their password with a code sent by {}", user.getId(), channel);
    }

    public void sendVerification(Long id, OtpChannel channel) {
        AppUser user = require(id);
        String destination = destination(user, channel);
        if (destination == null) {
            throw new NoDestinationException(channel);
        }
        if (channel == OtpChannel.EMAIL ? user.isEmailVerified() : user.isPhoneVerified()) {
            throw new AlreadyVerifiedException(channel);
        }
        otp.issue(id, purpose(channel), channel, destination);
    }

    @Transactional(noRollbackFor = OtpService.InvalidCodeException.class)
    public AppUser confirmVerification(Long id, OtpChannel channel, String code) {
        AppUser user = require(id);
        otp.verify(id, purpose(channel), code, c -> destination(user, c));
        if (channel == OtpChannel.EMAIL) {
            user.markEmailVerified();
        } else {
            user.markPhoneVerified();
        }
        audit.info("user {} verified their {}", id, channel == OtpChannel.EMAIL ? "email" : "phone");
        return user;
    }

    @Transactional(readOnly = true)
    public AppUser require(Long id) {
        return users.findById(id).orElseThrow(() -> new UserNotFoundException(id));
    }

    @Transactional
    public AppUser updateKyc(Long id, KycRequest request) {
        AppUser user = require(id);
        String pan = PanCheckService.normalise(request.pan());
        String name = request.name().trim();
        PhoneNumbers.Phone phone = PhoneNumbers.parse(PhoneNumbers.DEFAULT_COUNTRY, request.phone());
        PanCheck panCheck = panChecks.check(pan, name, request.dateOfBirth());
        user.updateKyc(name, request.dateOfBirth(), phone, cipher.encrypt(pan), maskPan(pan), panCheck,
                blankToNull(request.aadhaarLast4()), request.addressLine1().trim(), blankToNull(request.addressLine2()),
                request.city().trim(), request.state().trim(), request.pincode());
        return user;
    }

    @Transactional
    public AppUser reviewKyc(Long id, KycStatus status, String note) {
        AppUser user = require(id);
        user.reviewKyc(status, blankToNull(note));
        return user;
    }

    @Transactional(readOnly = true)
    public List<AppUser> search(String query, int limit) {
        String term = "%" + (query == null ? "" : query.trim().toLowerCase(Locale.ROOT)) + "%";
        return users.search(term, PageRequest.of(0, Math.max(1, Math.min(limit, 200))));
    }

    @Transactional
    public void delete(Long id) {
        try {
            trainingCopies.deleteByUserId(id);
        } catch (DataAccessException exception) {
            log.error("Could not delete MongoDB training copies of user {}. They stay unreadable because the user's key "
                    + "is deleted with the account, and MongoDB removes them at their expiry date.", id, exception);
        }
        users.deleteById(id);
        audit.info("user {} deleted their account", id);
    }

    private Optional<AppUser> find(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            return Optional.empty();
        }
        String value = normalise(identifier);
        return value.contains("@") ? users.findByEmail(value) : users.findByUsername(value);
    }

    private static String destination(AppUser user, OtpChannel channel) {
        if (channel == OtpChannel.EMAIL) {
            return user.getEmail();
        }
        return user.getMobile() == null ? null : user.getMobile().e164();
    }

    private static OtpPurpose purpose(OtpChannel channel) {
        return channel == OtpChannel.EMAIL ? OtpPurpose.EMAIL_VERIFICATION : OtpPurpose.PHONE_VERIFICATION;
    }

    private static TooManyRequestsException locked(Instant until, Instant now) {
        long minutes = Math.max(1, (Duration.between(now, until).toSeconds() + 59) / 60);
        return new TooManyRequestsException("Too many wrong passwords. Try again in " + minutes
                + " minutes, or reset your password.", Duration.between(now, until));
    }

    static String maskPan(String pan) {
        return pan.substring(0, 5) + "****" + pan.substring(9);
    }

    private static String normalise(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public static class AccountTakenException extends RuntimeException {
        public AccountTakenException(String message) {
            super(message);
        }
    }

    public static class BadLoginException extends RuntimeException {
        public BadLoginException() {
            super("Username or password is wrong.");
        }
    }

    public static class WrongPasswordException extends RuntimeException {
        public WrongPasswordException() {
            super("Current password is wrong.");
        }
    }

    public static class AlreadyVerifiedException extends RuntimeException {
        public AlreadyVerifiedException(OtpChannel channel) {
            super(channel == OtpChannel.EMAIL ? "Your email is already verified." : "Your mobile number is already verified.");
        }
    }

    public static class NoDestinationException extends RuntimeException {
        public NoDestinationException(OtpChannel channel) {
            super(channel == OtpChannel.EMAIL ? "Add an email address first." : "Add a mobile number first.");
        }
    }

    public static class UserNotFoundException extends RuntimeException {
        public UserNotFoundException(Long id) {
            super("User " + id + " not found.");
        }
    }
}
