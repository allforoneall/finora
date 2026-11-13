package com.mark1.tax.admin;

import com.mark1.tax.account.AccountService;
import com.mark1.tax.account.AppUser;
import com.mark1.tax.account.KycStatus;
import com.mark1.tax.account.PiiCipher;
import com.mark1.tax.account.UserView;
import com.mark1.tax.invoice.InvoiceView;
import com.mark1.tax.invoice.SavingsReport;
import com.mark1.tax.invoice.SavingsService;
import com.mark1.tax.profile.ProfileService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/users")
public class AdminController {

    private static final Logger audit = LoggerFactory.getLogger("mark1.audit");

    private final AccountService accounts;
    private final ProfileService profiles;
    private final SavingsService savings;
    private final PiiCipher cipher;

    public AdminController(AccountService accounts, ProfileService profiles, SavingsService savings, PiiCipher cipher) {
        this.accounts = accounts;
        this.profiles = profiles;
        this.savings = savings;
        this.cipher = cipher;
    }

    @GetMapping
    public List<UserSummary> search(@AuthenticationPrincipal Jwt jwt,
                                    @RequestParam(defaultValue = "") String query,
                                    @RequestParam(defaultValue = "50") int limit) {
        log(jwt, "search users query='" + query + "'");
        return accounts.search(query, limit).stream().map(UserSummary::of).toList();
    }

    @GetMapping("/{id}")
    public UserDetail user(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        log(jwt, "view user " + id);
        AppUser user = accounts.require(id);
        List<String> years = profiles.all(id).stream().map(ProfileService.ProfileView::year).toList();
        return new UserDetail(UserView.withFullPan(user, cipher), years);
    }

    @PutMapping("/{id}/kyc-status")
    public UserView reviewKyc(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @Valid @RequestBody KycReview review) {
        log(jwt, "set KYC of user " + id + " to " + review.status());
        return UserView.withFullPan(accounts.reviewKyc(id, review.status(), review.note()), cipher);
    }

    @GetMapping("/{id}/years/{year}/profile")
    public ProfileService.ProfileView profile(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @PathVariable String year) {
        log(jwt, "view profile of user " + id + " for " + year);
        accounts.require(id);
        return profiles.get(id, year);
    }

    @GetMapping("/{id}/years/{year}/invoices")
    public List<InvoiceView> invoices(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @PathVariable String year) {
        log(jwt, "view invoices of user " + id + " for " + year);
        accounts.require(id);
        return savings.invoices(id, year);
    }

    @GetMapping("/{id}/years/{year}/savings")
    public SavingsReport savings(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @PathVariable String year) {
        log(jwt, "view savings of user " + id + " for " + year);
        accounts.require(id);
        return savings.report(id, year);
    }

    private static void log(Jwt jwt, String action) {
        audit.info("admin token {} : {}", jwt.getId(), action);
    }

    public record UserSummary(Long id, String username, String email, String name, String maskedPan,
                              KycStatus kycStatus, Instant createdAt) {
        static UserSummary of(AppUser user) {
            return new UserSummary(user.getId(), user.getUsername(), user.getEmail(), user.getName(),
                    user.getMaskedPan(), user.getKycStatus(), user.getCreatedAt());
        }
    }

    public record UserDetail(UserView user, List<String> profileYears) {
    }

    public record KycReview(@NotNull KycStatus status, @Size(max = 300) String note) {
    }
}
