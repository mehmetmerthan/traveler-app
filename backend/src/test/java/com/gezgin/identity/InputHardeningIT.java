package com.gezgin.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** D-046 limits, ReDoS resistance of the input rules and the request size cap (ARCHITECTURE section 6). */
class InputHardeningIT extends IdentityTestBase {

    private static final Duration GENEROUS = Duration.ofSeconds(3);

    /** The shape that made the earlier email expression backtrack quadratically. */
    private static String evilEmail(int length) {
        return "a@" + "a.".repeat(length / 2) + "@";
    }

    @Test
    void theEmailExpressionIsLinearOnHostileInput() {
        String evil = evilEmail(100_000);

        assertTimeoutPreemptively(Duration.ofSeconds(1),
                () -> assertThat(Pattern.matches(IdentityInputs.EMAIL_REGEX, evil)).isFalse());
        assertTimeoutPreemptively(Duration.ofSeconds(1),
                () -> assertThat(Pattern.matches(IdentityInputs.EMAIL_REGEX, "a@" + "a.".repeat(50_000) + "aa")).isTrue());
    }

    @Test
    void aLongHostileEmailIsRejectedQuicklyOnEveryPublicOperation_D046() {
        String evil = evilEmail(60_000);

        assertTimeoutPreemptively(GENEROUS, () -> {
            GraphQlResponse register = register("abc", evil, PASSWORD);
            assertThat(register.errorCode()).isEqualTo("VALIDATION_FAILED");
            assertThat(requestReset(evil).errorCode()).isEqualTo("VALIDATION_FAILED");
            assertThat(resend(evil).errorCode()).isEqualTo("VALIDATION_FAILED");
            assertThat(verifyEmail(evil, "123456").errorCode()).isEqualTo("VALIDATION_FAILED");
            assertThat(resetPassword(evil, "123456", NEW_PASSWORD).errorCode()).isEqualTo("VALIDATION_FAILED");
            assertThat(register.<List<Map<String, String>>>path("$.errors[0].extensions.fields"))
                    .containsExactly(Map.of("field", "email", "rule", "Size"));
        });
        assertThat(count("SELECT count(*) FROM user_account")).isZero();
    }

    @Test
    void aBodyOverTheLimitIsRejectedBeforeParsing() {
        GraphQlResponse register = register("abc", evilEmail(100_000), PASSWORD);

        assertThat(register.status()).isEqualTo(413);
        assertThat(register.<String>path("$.errors[0].extensions.code")).isEqualTo("VALIDATION_FAILED");
        assertThat(requestReset(evilEmail(100_000)).status()).isEqualTo(413);
        assertThat(graphql("{ ping }").<String>path("$.data.ping")).isEqualTo("pong");
    }

    @Test
    void everyD046LimitHasAFieldError() {
        Map<String, Object> longLabel = new HashMap<>();
        longLabel.put("label", "x".repeat(101));
        longLabel.put("platform", "IOS");

        assertField(mutation("login", "LoginInput", AUTH_FIELDS,
                Map.of("login", "a".repeat(255), "password", PASSWORD), null), "login");
        assertField(mutation("login", "LoginInput", AUTH_FIELDS,
                Map.of("login", "abc", "password", "p".repeat(129)), null), "password");
        assertField(mutation("login", "LoginInput", AUTH_FIELDS,
                Map.of("login", "abc", "password", PASSWORD, "device", longLabel), null), "device.label");
        assertField(mutation("verifyEmail", "VerifyEmailInput", AUTH_FIELDS,
                Map.of("email", "a@b.co", "code", "123456", "device", longLabel), null), "device.label");
        assertField(refresh("t".repeat(257)), "refreshToken");
        assertField(logoutAnonymouslyValid("t".repeat(257)), "refreshToken");
        for (String code : new String[] {"12345", "1234567", "abcdef", "12 456", "１２３４５６"}) {
            assertField(verifyEmail("a@b.co", code), "code");
            assertField(resetPassword("a@b.co", code, NEW_PASSWORD), "code");
        }
    }

    private GraphQlResponse logoutAnonymouslyValid(String token) {
        return logout(token, createSignedInUser().accessToken());
    }

    private static void assertField(GraphQlResponse response, String field) {
        assertThat(response.errorCode()).as(response.body()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.<List<Map<String, String>>>path("$.errors[0].extensions.fields"))
                .extracting(f -> f.get("field")).contains(field);
    }

    @Test
    void deviceLabelAtTheLimitIsAccepted() {
        registerVerified("abc", "abc@example.com");
        Map<String, Object> device = new HashMap<>();
        device.put("label", "x".repeat(100));

        GraphQlResponse response = mutation("login", "LoginInput", AUTH_FIELDS,
                Map.of("login", "abc", "password", PASSWORD, "device", device), null);

        assertThat(response.value("$.errors")).isNull();
    }

    @Test
    void aFailureAfterTheInsertLeavesNothingBehind_BR16_5() {
        // The verification cooldown of this email is already used up, so register fails after the rows were inserted.
        rateLimiter.hit("cooldown:EMAIL_VERIFY:late@example.com", 1, Duration.ofHours(1));

        GraphQlResponse response = register("late.user", "late@example.com", PASSWORD);

        assertThat(response.errorCode()).isEqualTo("RATE_LIMITED");
        assertThat(count("SELECT count(*) FROM user_account")).isZero();
        assertThat(count("SELECT count(*) FROM user_profile")).isZero();
        assertThat(count("SELECT count(*) FROM user_stats")).isZero();
        assertThat(count("SELECT count(*) FROM verification_code")).isZero();
        assertThat(mailsTo("late@example.com")).isEmpty();
    }
}
