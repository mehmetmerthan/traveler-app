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

    private static String base64Url(byte[] bytes) {
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** A token with the claims of a valid one, signed by hand with the given JWS algorithm and the correct key. */
    private String handSigned(String jwsAlg, String macAlg) throws Exception {
        String header = base64Url(("{\"alg\":\"" + jwsAlg + "\"}").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String payload = base64Url(("{\"sub\":\"" + USER + "\",\"iss\":\"gezgin\",\"exp\":"
                + clock.instant().plus(Duration.ofMinutes(5)).getEpochSecond() + "}")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String signingInput = header + "." + payload;
        if (macAlg == null) {
            return signingInput + ".";
        }
        javax.crypto.Mac mac = javax.crypto.Mac.getInstance(macAlg);
        mac.init(new javax.crypto.spec.SecretKeySpec(SECRET.getBytes(java.nio.charset.StandardCharsets.UTF_8), macAlg));
        return signingInput + "." + base64Url(mac.doFinal(signingInput.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    @Test
    void onlyHs256IsAccepted_AlgorithmPinning() throws Exception {
        assertThat(verifier.verify(handSigned("HS256", "HmacSHA256"))).isPresent();
        assertThat(verifier.verify(handSigned("none", null))).isEmpty();
        assertThat(verifier.verify(handSigned("HS384", "HmacSHA384"))).isEmpty();
        assertThat(verifier.verify(handSigned("HS512", "HmacSHA512"))).isEmpty();
    }

    @Test
    void tooShortSecretFailsFast() {
        assertThatThrownBy(() -> new JwtAccessTokenVerifier("short", "gezgin", clock))
                .isInstanceOf(IllegalStateException.class);
    }
}
