package com.gezgin.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.settings.Settings;
import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** BR-16.6, BR-16.3 and D-013: emailed codes, attempts, expiry, replacement and resend cooldown. */
class VerificationIT extends IdentityTestBase {

    private static final String EMAIL = "ayse@example.com";

    @BeforeEach
    void registerAccount() {
        register("ayse.y", EMAIL, PASSWORD);
    }

    private static String wrongCode(String right) {
        return right.equals("000000") ? "111111" : "000000";
    }

    @Test
    void aCorrectCodeVerifiesTheEmailStartsASessionAndCannotBeReused_BR16_6() {
        String code = latestCode(EMAIL);

        GraphQlResponse response = verifyEmail(EMAIL, code);

        assertThat(response.value("$.errors")).isNull();
        assertThat(response.<Boolean>path("$.data.verifyEmail.account.emailVerified")).isTrue();
        assertThat(response.<String>path("$.data.verifyEmail.account.username")).isEqualTo("ayse.y");
        assertThat(response.<String>path("$.data.verifyEmail.accessToken")).isNotBlank();
        assertThat(response.<String>path("$.data.verifyEmail.refreshToken")).isNotBlank();
        assertThat(jdbc.queryForObject("SELECT device_label FROM user_session", String.class)).isEqualTo("Pixel 8");
        assertThat(jdbc.queryForObject("SELECT platform FROM user_session", String.class)).isEqualTo("ANDROID");
        assertThat(verifyEmail(EMAIL, code).errorCode()).isEqualTo("INVALID_CODE");
        assertThat(me(response.path("$.data.verifyEmail.accessToken")).<String>path("$.data.me.email"))
                .isEqualTo(EMAIL);
    }

    @Test
    void theCodeHasSixDigitsAndIsStoredOnlyAsAHash_D013() {
        String code = latestCode(EMAIL);

        assertThat(code).matches("\\d{6}");
        String stored = jdbc.queryForObject("SELECT code_hash FROM verification_code", String.class);
        assertThat(stored).isNotEqualTo(code).doesNotContain(code).hasSize(64);
    }

    @Test
    void aWrongCodeIsInvalidAndDoesNotVerify_BR16_6() {
        String wrong = wrongCode(latestCode(EMAIL));

        assertThat(verifyEmail(EMAIL, wrong).errorCode()).isEqualTo("INVALID_CODE");
        assertThat(jdbc.queryForObject("SELECT email_verified_at FROM user_account", java.sql.Timestamp.class)).isNull();
        assertThat(count("SELECT attempts FROM verification_code")).isEqualTo(1);
    }

    @Test
    void anUnknownEmailAnswersLikeAWrongCode_BR16_3() {
        assertThat(verifyEmail("nobody@example.com", "123456").errorCode()).isEqualTo("INVALID_CODE");
    }

    @Test
    void tooManyWrongAttemptsInvalidateTheCodeEvenForTheRightOne_BR16_6() {
        String code = latestCode(EMAIL);
        String wrong = wrongCode(code);
        int max = settings.get(Settings.AUTH_CODE_MAX_ATTEMPTS);

        for (int attempt = 1; attempt < max; attempt++) {
            assertThat(verifyEmail(EMAIL, wrong).errorCode()).as("attempt %d", attempt).isEqualTo("INVALID_CODE");
        }
        assertThat(verifyEmail(EMAIL, wrong).errorCode()).isEqualTo("TOO_MANY_ATTEMPTS");
        assertThat(verifyEmail(EMAIL, code).errorCode()).isEqualTo("TOO_MANY_ATTEMPTS");

        // A new code replaces the blocked one and works again.
        clock.advance(Duration.ofSeconds(61));
        assertThat(resend(EMAIL).value("$.errors")).isNull();
        assertThat(verifyEmail(EMAIL, latestCode(EMAIL)).value("$.errors")).isNull();
    }

    @Test
    void theAttemptLimitIsReadFromRuntimeSettings_BR2() {
        settings.set(Settings.AUTH_CODE_MAX_ATTEMPTS, 2, null);
        String wrong = wrongCode(latestCode(EMAIL));

        assertThat(verifyEmail(EMAIL, wrong).errorCode()).isEqualTo("INVALID_CODE");
        assertThat(verifyEmail(EMAIL, wrong).errorCode()).isEqualTo("TOO_MANY_ATTEMPTS");
    }

    @Test
    void anExpiredCodeIsRejectedAndTheTtlComesFromSettings_BR16_6() {
        String code = latestCode(EMAIL);

        clock.advance(Duration.ofMinutes(15).minusSeconds(1));
        GraphQlResponse justInTime = verifyEmail(EMAIL, code);
        assertThat(justInTime.value("$.errors")).isNull();

        cleanDatabase();
        settings.invalidate();
        register("ayse.y", EMAIL, PASSWORD);
        String second = latestCode(EMAIL);
        clock.advance(Duration.ofMinutes(15));
        assertThat(verifyEmail(EMAIL, second).errorCode()).isEqualTo("CODE_EXPIRED");

        settings.set(Settings.AUTH_CODE_TTL_MINUTES, 5, null);
        clock.advance(Duration.ofSeconds(61));
        resend(EMAIL);
        String third = latestCode(EMAIL);
        clock.advance(Duration.ofMinutes(5));
        assertThat(verifyEmail(EMAIL, third).errorCode()).isEqualTo("CODE_EXPIRED");
    }

    @Test
    void anExpiredCodeDoesNotCountAsAnAttempt_BR16_6() {
        String code = latestCode(EMAIL);
        clock.advance(Duration.ofMinutes(16));

        verifyEmail(EMAIL, wrongCode(code));

        assertThat(count("SELECT attempts FROM verification_code")).isZero();
    }

    @Test
    void resendWithinTheCooldownIsRateLimitedWithRetryAfter_BR16_6() {
        GraphQlResponse early = resend(EMAIL);

        assertThat(early.errorCode()).isEqualTo("RATE_LIMITED");
        int retryAfter = early.path("$.errors[0].extensions.retryAfterSeconds");
        assertThat(retryAfter).isBetween(1, 60);
        assertThat(mailsTo(EMAIL)).hasSize(1);

        clock.advance(Duration.ofSeconds(59));
        assertThat(resend(EMAIL).errorCode()).isEqualTo("RATE_LIMITED");
        clock.advance(Duration.ofSeconds(2));
        GraphQlResponse later = resend(EMAIL);
        assertThat(later.value("$.errors")).isNull();
        assertThat(later.<Integer>path("$.data.resendVerificationCode.resendCooldownSeconds")).isEqualTo(60);
        assertThat(mailsTo(EMAIL)).hasSize(2);
    }

    @Test
    void theCooldownIsASettingNotAConstant_BR2() {
        settings.set(Settings.AUTH_CODE_RESEND_COOLDOWN_SECONDS, 10, null);
        register("second", "second@example.com", PASSWORD);

        assertThat(resend("second@example.com").<Integer>path("$.errors[0].extensions.retryAfterSeconds"))
                .isBetween(1, 10);
        clock.advance(Duration.ofSeconds(11));
        assertThat(resend("second@example.com").<Integer>path("$.data.resendVerificationCode.resendCooldownSeconds"))
                .isEqualTo(10);
    }

    @Test
    void aNewCodeInvalidatesThePreviousOne_BR16_6() {
        String first = latestCode(EMAIL);
        clock.advance(Duration.ofSeconds(61));
        resend(EMAIL);
        String second = latestCode(EMAIL);

        assertThat(count("SELECT count(*) FROM verification_code")).isEqualTo(1);
        if (!first.equals(second)) {
            assertThat(verifyEmail(EMAIL, first).errorCode()).isEqualTo("INVALID_CODE");
        }
        assertThat(verifyEmail(EMAIL, second).value("$.errors")).isNull();
    }

    @Test
    void resendAnswersIdenticallyForUnknownVerifiedAndPendingAccounts_BR16_3() {
        registerVerified("verified.user", "verified@example.com");
        mailbox.clear();
        clock.advance(Duration.ofSeconds(61));

        GraphQlResponse pending = resend(EMAIL);
        GraphQlResponse unknown = resend("nobody@example.com");
        GraphQlResponse verified = resend("verified@example.com");

        for (GraphQlResponse response : new GraphQlResponse[] {pending, unknown, verified}) {
            assertThat(response.value("$.errors")).isNull();
            assertThat(response.<Integer>path("$.data.resendVerificationCode.resendCooldownSeconds")).isEqualTo(60);
            assertThat(response.<Integer>path("$.data.resendVerificationCode.codeTtlMinutes")).isEqualTo(15);
        }
        assertThat(unknown.<String>path("$.data.resendVerificationCode.email")).isEqualTo("nobody@example.com");
        assertThat(mailsTo(EMAIL)).hasSize(1);
        assertThat(mailsTo("nobody@example.com")).isEmpty();
        assertThat(mailsTo("verified@example.com")).isEmpty();
    }

    @Test
    void theCooldownAppliesToUnknownEmailsToo_BR16_3() {
        assertThat(resend("nobody@example.com").value("$.errors")).isNull();

        GraphQlResponse second = resend("nobody@example.com");

        assertThat(second.errorCode()).isEqualTo("RATE_LIMITED");
        assertThat(second.<Integer>path("$.errors[0].extensions.retryAfterSeconds")).isBetween(1, 60);
    }

    @Test
    void emailsAreNormalizedForTheCooldownKey_BR16_3() {
        resend("Nobody@Example.com");

        assertThat(resend(" nobody@example.COM").errorCode()).isEqualTo("RATE_LIMITED");
    }
}
