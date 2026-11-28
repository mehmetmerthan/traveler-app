package com.gezgin.common.security;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * Verifies HS256-signed JWT access tokens with Spring Security's JOSE support (D-024).
 * Expected claims: {@code sub} (account UUID), {@code iss}, {@code exp}, and optionally {@code role}
 * (defaults to {@code USER}) and {@code sid} (session id, D-047). This class only checks the token
 * itself; whether the account and session are still usable is {@link SessionCheckingTokenVerifier}.
 */
public final class JwtAccessTokenVerifier implements AccessTokenVerifier {

    /** HS256 needs a key of at least 256 bits. */
    static final int MIN_SECRET_BYTES = 32;

    private static final Logger LOG = LoggerFactory.getLogger(JwtAccessTokenVerifier.class);

    private final NimbusJwtDecoder decoder;

    /**
     * @param secret signing key text; blank disables verification (every token is rejected)
     */
    public JwtAccessTokenVerifier(String secret, String issuer, Clock clock) {
        if (secret == null || secret.isBlank()) {
            LOG.warn("No token signing key configured: every bearer token will be rejected");
            this.decoder = null;
            return;
        }
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "gezgin.token.secret must be at least " + MIN_SECRET_BYTES + " bytes for HS256");
        }
        SecretKey key = new SecretKeySpec(bytes, "HmacSHA256");
        NimbusJwtDecoder nimbus = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        JwtTimestampValidator timestamps = new JwtTimestampValidator(Duration.ZERO);
        timestamps.setClock(clock);
        OAuth2TokenValidator<Jwt> issuerValidator = new JwtClaimValidator<String>("iss", issuer::equals);
        nimbus.setJwtValidator(new DelegatingOAuth2TokenValidator<>(timestamps, issuerValidator));
        this.decoder = nimbus;
    }

    @Override
    public Optional<AuthenticatedUser> verify(String token) {
        if (decoder == null) {
            return Optional.empty();
        }
        try {
            Jwt jwt = decoder.decode(token);
            String role = jwt.getClaimAsString("role");
            String sid = jwt.getClaimAsString("sid");
            return Optional.of(new AuthenticatedUser(UUID.fromString(jwt.getSubject()), role == null ? "USER" : role,
                    sid == null ? null : UUID.fromString(sid)));
        } catch (JwtException | IllegalArgumentException | NullPointerException e) {
            return Optional.empty();
        }
    }
}
