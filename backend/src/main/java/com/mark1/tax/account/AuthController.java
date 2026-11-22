package com.mark1.tax.account;

import com.mark1.tax.otp.OtpChannel;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Locale;

@RestController
public class AuthController {

    private static final String EMAIL_PATTERN = "[^@\\s]+@[^@\\s]+\\.[^@\\s]+";

    private final AccountService accounts;
    private final TokenService tokens;

    public AuthController(AccountService accounts, TokenService tokens) {
        this.accounts = accounts;
        this.tokens = tokens;
    }

    @PostMapping("/api/v1/auth/register")
    public ResponseEntity<TokenResponse> register(@Valid @RequestBody RegisterRequest request) {
        AppUser user = accounts.register(request.username(), request.password(), request.name(), request.email(),
                request.phoneCountry(), request.phone());
        return ResponseEntity.status(HttpStatus.CREATED).body(token(user));
    }

    @PostMapping("/api/v1/auth/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        return token(accounts.login(request.username(), request.password()));
    }

    @PostMapping("/api/v1/auth/password/forgot")
    public ResponseEntity<MessageResponse> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        OtpChannel channel = request.channel() == null ? OtpChannel.EMAIL : request.channel();
        accounts.requestPasswordReset(request.identifier(), channel);
        String where = channel == OtpChannel.EMAIL ? "registered email" : "registered mobile number";
        return ResponseEntity.accepted().body(new MessageResponse(
                "If an account matches, a 6-digit code has been sent to its " + where + ". It expires in 10 minutes."));
    }

    @PostMapping("/api/v1/auth/password/reset")
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        accounts.resetPassword(request.identifier(), request.code(), request.newPassword());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/me")
    public UserView me(@AuthenticationPrincipal Jwt jwt) {
        return UserView.of(accounts.require(CurrentUser.id(jwt)));
    }

    /** Signs out every other device; the response carries a fresh token for this one. */
    @PutMapping("/api/v1/me/password")
    public TokenResponse changePassword(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChangePasswordRequest request) {
        return token(accounts.changePassword(CurrentUser.id(jwt), request.currentPassword(), request.newPassword()));
    }

    /** {@code channel} is {@code email} or {@code sms}. */
    @PostMapping("/api/v1/me/verification/{channel}")
    public ResponseEntity<MessageResponse> sendVerification(@AuthenticationPrincipal Jwt jwt, @PathVariable String channel) {
        OtpChannel parsed = channel(channel);
        accounts.sendVerification(CurrentUser.id(jwt), parsed);
        return ResponseEntity.accepted().body(new MessageResponse("A 6-digit code has been sent to your "
                + (parsed == OtpChannel.EMAIL ? "email" : "mobile number") + ". It expires in 10 minutes."));
    }

    @PostMapping("/api/v1/me/verification/{channel}/confirm")
    public UserView confirmVerification(@AuthenticationPrincipal Jwt jwt, @PathVariable String channel,
                                        @Valid @RequestBody VerifyCodeRequest request) {
        return UserView.of(accounts.confirmVerification(CurrentUser.id(jwt), channel(channel), request.code()));
    }

    @PutMapping("/api/v1/me/kyc")
    public UserView kyc(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody KycRequest request) {
        return UserView.of(accounts.updateKyc(CurrentUser.id(jwt), request));
    }

    @DeleteMapping("/api/v1/me")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt) {
        accounts.delete(CurrentUser.id(jwt));
        return ResponseEntity.noContent().build();
    }

    private TokenResponse token(AppUser user) {
        TokenService.IssuedToken issued = tokens.issue(user);
        return new TokenResponse(issued.token(), issued.expiresAt(), UserView.of(user));
    }

    private static OtpChannel channel(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "email" -> OtpChannel.EMAIL;
            case "sms", "phone" -> OtpChannel.SMS;
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Channel must be 'email' or 'sms'.");
        };
    }

    public record RegisterRequest(
            @NotBlank @Pattern(regexp = "[A-Za-z0-9._-]{3,50}", message = "must be 3 to 50 letters, digits, dots, dashes or underscores") String username,
            @NotBlank @Size(max = 128) String password,
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Email(regexp = EMAIL_PATTERN, message = "must be a valid email address") @Size(max = 254) String email,
            @NotBlank @Size(max = 20) String phone,
            @Pattern(regexp = "[A-Za-z]{2}", message = "must be a 2-letter country code such as IN") String phoneCountry
    ) {
    }

    /** {@code username} may also be the account's email address. */
    public record LoginRequest(@NotBlank @Size(max = 254) String username, @NotBlank @Size(max = 128) String password) {
    }

    /** {@code identifier} is the username or the email address; {@code channel} defaults to EMAIL. */
    public record ForgotPasswordRequest(@NotBlank @Size(max = 254) String identifier, OtpChannel channel) {
    }

    public record ResetPasswordRequest(
            @NotBlank @Size(max = 254) String identifier,
            @NotBlank @Pattern(regexp = "\\d{6}", message = "must be the 6-digit code") String code,
            @NotBlank @Size(max = 128) String newPassword
    ) {
    }

    public record ChangePasswordRequest(@NotBlank @Size(max = 128) String currentPassword,
                                        @NotBlank @Size(max = 128) String newPassword) {
    }

    public record VerifyCodeRequest(@NotBlank @Pattern(regexp = "\\d{6}", message = "must be the 6-digit code") String code) {
    }

    public record TokenResponse(String token, Instant expiresAt, UserView user) {
    }

    public record MessageResponse(String message) {
    }
}
