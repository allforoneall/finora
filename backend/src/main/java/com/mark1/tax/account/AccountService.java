package com.mark1.tax.account;

import com.mark1.tax.pan.PanCheck;
import com.mark1.tax.pan.PanCheckService;
import com.mark1.tax.training.Form16TrainingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);

    private final AppUserRepository users;
    private final PasswordEncoder passwords;
    private final PiiCipher cipher;
    private final Form16TrainingRepository trainingCopies;
    private final PanCheckService panChecks;
    private final String dummyHash;

    public AccountService(AppUserRepository users, PasswordEncoder passwords, PiiCipher cipher,
                          Form16TrainingRepository trainingCopies, PanCheckService panChecks) {
        this.users = users;
        this.passwords = passwords;
        this.cipher = cipher;
        this.trainingCopies = trainingCopies;
        this.panChecks = panChecks;
        this.dummyHash = passwords.encode("timing-equaliser");
    }

    @Transactional
    public AppUser register(String username, String password, String name, String email) {
        String login = normalise(username);
        String mail = email == null || email.isBlank() ? null : normalise(email);
        if (users.existsByUsername(login)) {
            throw new AccountTakenException("This username is already taken.");
        }
        if (mail != null && users.existsByEmail(mail)) {
            throw new AccountTakenException("An account with this email already exists.");
        }
        return users.save(new AppUser(login, mail, name.trim(), passwords.encode(password)));
    }

    @Transactional(readOnly = true)
    public AppUser login(String username, String password) {
        AppUser user = users.findByUsername(normalise(username)).orElse(null);
        String hash = user == null ? dummyHash : user.getPasswordHash();
        boolean matches = passwords.matches(password, hash);
        if (user == null || !matches) {
            throw new BadLoginException();
        }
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
        PanCheck panCheck = panChecks.check(pan, name, request.dateOfBirth());
        user.updateKyc(name, request.dateOfBirth(), request.phone(), cipher.encrypt(pan), maskPan(pan), panCheck,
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

    public static class UserNotFoundException extends RuntimeException {
        public UserNotFoundException(Long id) {
            super("User " + id + " not found.");
        }
    }
}
