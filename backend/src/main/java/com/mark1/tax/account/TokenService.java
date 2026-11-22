package com.mark1.tax.account;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
public class TokenService {

    public static final String ISSUER = "mark1";
    public static final String ROLES = "roles";
    public static final String ROLE_USER = "USER";
    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ADMIN_SUBJECT = "admin";
    public static final String TOKEN_VERSION = "ver";

    private final JwtEncoder encoder;
    private final JwtProperties jwt;
    private final AdminProperties admin;

    public TokenService(JwtEncoder encoder, JwtProperties jwt, AdminProperties admin) {
        this.encoder = encoder;
        this.jwt = jwt;
        this.admin = admin;
    }

    public IssuedToken issue(AppUser user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(jwt.validity());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim("username", user.getUsername())
                .claim(TOKEN_VERSION, user.getTokenVersion())
                .claim(ROLES, List.of(ROLE_USER))
                .build();
        return encode(claims, expiresAt);
    }

    public IssuedToken issueAdmin() {
        if (!admin.enabled()) {
            throw new IllegalStateException("Set MARK1_ADMIN_TOKEN_ID before issuing an admin token.");
        }
        Instant now = Instant.now();
        Instant expiresAt = now.plus(admin.tokenValidity());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(ADMIN_SUBJECT)
                .id(admin.tokenId())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim(ROLES, List.of(ROLE_ADMIN))
                .build();
        return encode(claims, expiresAt);
    }

    private IssuedToken encode(JwtClaimsSet claims, Instant expiresAt) {
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        return new IssuedToken(token, expiresAt);
    }

    public record IssuedToken(String token, Instant expiresAt) {
    }
}
