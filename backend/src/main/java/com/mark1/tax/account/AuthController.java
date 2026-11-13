package com.mark1.tax.account;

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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
public class AuthController {

    private final AccountService accounts;
    private final TokenService tokens;

    public AuthController(AccountService accounts, TokenService tokens) {
        this.accounts = accounts;
        this.tokens = tokens;
    }

    @PostMapping("/api/v1/auth/register")
    public ResponseEntity<TokenResponse> register(@Valid @RequestBody RegisterRequest request) {
        AppUser user = accounts.register(request.username(), request.password(), request.name(), request.email());
        return ResponseEntity.status(HttpStatus.CREATED).body(token(user));
    }

    @PostMapping("/api/v1/auth/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        return token(accounts.login(request.username(), request.password()));
    }

    @GetMapping("/api/v1/me")
    public UserView me(@AuthenticationPrincipal Jwt jwt) {
        return UserView.of(accounts.require(CurrentUser.id(jwt)));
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

    public record RegisterRequest(
            @NotBlank @Pattern(regexp = "[A-Za-z0-9._-]{3,50}", message = "must be 3 to 50 letters, digits, dots, dashes or underscores") String username,
            @NotBlank @Size(min = 8, max = 128) String password,
            @NotBlank @Size(max = 120) String name,
            @Email @Size(max = 254) String email
    ) {
    }

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {
    }

    public record TokenResponse(String token, Instant expiresAt, UserView user) {
    }
}
