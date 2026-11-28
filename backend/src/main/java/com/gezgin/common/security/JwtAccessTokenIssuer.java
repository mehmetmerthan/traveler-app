package com.gezgin.common.security;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

/**
 * Issues HS256 access tokens (D-024, D-047) with the claims {@code sub}, {@code sid}, {@code role},
 * {@code iss}, {@code iat} and {@code exp}. It is the counterpart of {@link JwtAccessTokenVerifier}.
 */
public final class JwtAccessTokenIssuer {

    private final JwtEncoder encoder;
    private final String issuer;
    private final Clock clock;

    /**
     * @param secret signing key text, at least 32 bytes; a blank key makes {@link #issue} fail
     */
    public JwtAccessTokenIssuer(String secret, String issuer, Clock clock) {
        this.issuer = issuer;
        this.clock = clock;
        if (secret == null || secret.isBlank()) {
            this.encoder = null;
            return;
        }
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < JwtAccessTokenVerifier.MIN_SECRET_BYTES) {
            throw new IllegalStateException("gezgin.token.secret must be at least "
                    + JwtAccessTokenVerifier.MIN_SECRET_BYTES + " bytes for HS256");
        }
        SecretKey key = new SecretKeySpec(bytes, "HmacSHA256");
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    /** Issues a token that expires at {@code expiresAt}. */
    public String issue(UUID userId, UUID sessionId, String role, Instant expiresAt) {
        if (encoder == null) {
            throw new IllegalStateException("No token signing key configured (gezgin.token.secret)");
        }
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(userId.toString())
                .issuedAt(clock.instant())
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString())
                .claim("sid", sessionId.toString())
                .claim("role", role)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
