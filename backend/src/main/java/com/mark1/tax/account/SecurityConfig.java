package com.mark1.tax.account;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.List;

@Configuration
@EnableConfigurationProperties({JwtProperties.class, AdminProperties.class})
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);
    private static final int MIN_SECRET_BYTES = 32;

    @Bean
    @ConditionalOnWebApplication
    SecurityFilterChain api(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(headers -> headers
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                        .frameOptions(frame -> frame.deny()))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/auth/**").permitAll()
                        .requestMatchers("/api/v1/tax/**", "/api/v1/form16/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/pincodes/*").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers("/api/v1/me", "/api/v1/me/**").hasRole(TokenService.ROLE_USER)
                        .requestMatchers("/api/v1/admin/**").hasRole(TokenService.ROLE_ADMIN)
                        .anyRequest().denyAll())
                .oauth2ResourceServer(server -> server.jwt(jwt -> jwt.jwtAuthenticationConverter(rolesConverter())))
                .build();
    }

    private static JwtAuthenticationConverter rolesConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName(TokenService.ROLES);
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }

    @Bean
    SecretKey jwtKey(JwtProperties properties) {
        byte[] bytes;
        if (properties.secret() == null || properties.secret().isBlank()) {
            bytes = new byte[MIN_SECRET_BYTES];
            new SecureRandom().nextBytes(bytes);
            log.warn("MARK1_JWT_SECRET is not set. Using a random key, so tokens stop working when the server restarts.");
        } else {
            bytes = properties.secret().getBytes(StandardCharsets.UTF_8);
            if (bytes.length < MIN_SECRET_BYTES) {
                throw new IllegalStateException("MARK1_JWT_SECRET must be at least 32 bytes.");
            }
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtKey));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtKey, AdminProperties admin, AppUserRepository users) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtKey).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(TokenService.ISSUER), adminTokenValidator(admin), userTokenValidator(users)));
        return decoder;
    }

    /** Rejects tokens of deleted accounts and tokens issued before the user's last password change or reset. */
    static OAuth2TokenValidator<Jwt> userTokenValidator(AppUserRepository users) {
        OAuth2Error revoked = new OAuth2Error("invalid_token", "Token is no longer valid. Sign in again.", null);
        return jwt -> {
            List<String> roles = jwt.getClaimAsStringList(TokenService.ROLES);
            if (roles == null || !roles.contains(TokenService.ROLE_USER)) {
                return OAuth2TokenValidatorResult.success();
            }
            Long id;
            try {
                id = Long.valueOf(jwt.getSubject());
            } catch (NumberFormatException exception) {
                return OAuth2TokenValidatorResult.failure(revoked);
            }
            Object claim = jwt.getClaim(TokenService.TOKEN_VERSION);
            int version = claim instanceof Number number ? number.intValue() : 0;
            boolean current = users.findTokenVersion(id).map(stored -> stored == version).orElse(false);
            return current ? OAuth2TokenValidatorResult.success() : OAuth2TokenValidatorResult.failure(revoked);
        };
    }

    static OAuth2TokenValidator<Jwt> adminTokenValidator(AdminProperties admin) {
        OAuth2Error revoked = new OAuth2Error("invalid_token", "Admin token is disabled or revoked.", null);
        return jwt -> {
            List<String> roles = jwt.getClaimAsStringList(TokenService.ROLES);
            if (roles == null || !roles.contains(TokenService.ROLE_ADMIN)) {
                return OAuth2TokenValidatorResult.success();
            }
            boolean current = admin.enabled() && admin.tokenId().equals(jwt.getId())
                    && TokenService.ADMIN_SUBJECT.equals(jwt.getSubject());
            return current ? OAuth2TokenValidatorResult.success() : OAuth2TokenValidatorResult.failure(revoked);
        };
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }
}
