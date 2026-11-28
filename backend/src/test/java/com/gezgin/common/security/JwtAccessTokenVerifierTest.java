package com.gezgin.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gezgin.support.IntegrationTestBase;
import com.gezgin.support.MutableClock;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JwtAccessTokenVerifierTest {

    private static final String SECRET = "unit-test-signing-key-0123456789-0123456789";
    private static final UUID USER = UUID.fromString("11111111-2222-3333-4444-555555555555");

    private final MutableClock clock = new MutableClock();
    private JwtAccessTokenVerifier verifier;

    @BeforeEach
    void setUp() {
        verifier = new JwtAccessTokenVerifier(SECRET, "gezgin", clock);
    }

    private String token(String secret, String issuer, Duration validFor) {
        return IntegrationTestBase.signedToken(secret, issuer, USER, "ADMIN", clock.instant().plus(validFor));
    }

    @Test
    void acceptsAValidToken() {
        var user = verifier.verify(token(SECRET, "gezgin", Duration.ofMinutes(15)));
        assertThat(user).contains(new AuthenticatedUser(USER, "ADMIN"));
    }

    @Test
    void rejectsAnExpiredTokenUsingTheInjectedClock() {
        String token = token(SECRET, "gezgin", Duration.ofMinutes(15));
        clock.advance(Duration.ofMinutes(14));
        assertThat(verifier.verify(token)).isPresent();
        clock.advance(Duration.ofMinutes(2));
        assertThat(verifier.verify(token)).isEmpty();
    }

    @Test
    void rejectsWrongKeyWrongIssuerAndGarbage() {
        assertThat(verifier.verify(token("another-signing-key-0123456789-0123456789", "gezgin", Duration.ofMinutes(5))))
                .isEmpty();
        assertThat(verifier.verify(token(SECRET, "someone-else", Duration.ofMinutes(5)))).isEmpty();
        assertThat(verifier.verify("not-a-jwt")).isEmpty();
        assertThat(verifier.verify("")).isEmpty();
    }

    @Test
    void blankSecretRejectsEveryToken() {
        JwtAccessTokenVerifier disabled = new JwtAccessTokenVerifier("", "gezgin", clock);
        assertThat(disabled.verify(token(SECRET, "gezgin", Duration.ofMinutes(5)))).isEmpty();
    }

    @Test
    void tooShortSecretFailsFast() {
        assertThatThrownBy(() -> new JwtAccessTokenVerifier("short", "gezgin", clock))
                .isInstanceOf(IllegalStateException.class);
    }
}
