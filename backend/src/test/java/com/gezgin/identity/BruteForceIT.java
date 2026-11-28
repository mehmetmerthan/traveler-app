package com.gezgin.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.settings.Settings;
import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/** BR-16.12 and D-022: brute-force protection with the controlled clock. */
class BruteForceIT extends IdentityTestBase {

    private static final String EMAIL = "ayse@example.com";
    private static final String USERNAME = "ayse.y";

    private static void assertRateLimited(GraphQlResponse response) {
        assertThat(response.errorCode()).isEqualTo("RATE_LIMITED");
        assertThat(response.<Integer>path("$.errors[0].extensions.retryAfterSeconds")).isPositive();
    }

    @Test
    void repeatedFailedSignInsBlockTheLoginEvenForTheRightPasswordUntilTheWindowEnds_BR16_12() {
        registerVerified(USERNAME, EMAIL);
        for (int i = 0; i < 10; i++) {
            assertThat(login(USERNAME, "Wrong1Password").errorCode()).isEqualTo("INVALID_CREDENTIALS");
        }

        assertRateLimited(login(USERNAME, PASSWORD));
        assertRateLimited(login(USERNAME, "Wrong1Password"));

        clock.advance(Duration.ofMinutes(14));
        assertRateLimited(login(USERNAME, PASSWORD));
        clock.advance(Duration.ofMinutes(2));
        assertThat(login(USERNAME, PASSWORD).value("$.errors")).isNull();
    }

    @Test
    void unknownLoginsAreLimitedExactlyLikeKnownOnes_BR16_3_BR16_12() {
        for (int i = 0; i < 10; i++) {
            assertThat(login("ghost", PASSWORD).errorCode()).isEqualTo("INVALID_CREDENTIALS");
        }

        assertRateLimited(login("ghost", PASSWORD));
    }

    @Test
    void aSuccessfulSignInResetsTheFailureCount_BR16_12() {
        registerVerified(USERNAME, EMAIL);
        for (int round = 0; round < 3; round++) {
            for (int i = 0; i < 9; i++) {
                login(USERNAME, "Wrong1Password");
            }
            assertThat(login(USERNAME, PASSWORD).value("$.errors")).as("round %d", round).isNull();
        }
    }

    @Test
    void manyFailuresFromOneAddressBlockEveryLoginFromIt_BR16_12() {
        for (int i = 0; i < 50; i++) {
            login("ghost" + i, PASSWORD);
        }

        assertRateLimited(login("someone.else", PASSWORD));

        clock.advance(Duration.ofMinutes(16));
        assertThat(login("someone.else", PASSWORD).errorCode()).isEqualTo("INVALID_CREDENTIALS");
    }

    @Test
    void codeVerificationAttemptsPerEmailAreLimitedAcrossCodes_BR16_12() {
        settings.set(Settings.AUTH_CODE_MAX_ATTEMPTS, 1000, null);
        register(USERNAME, EMAIL, PASSWORD);
        String wrong = latestCode(EMAIL).equals("000000") ? "111111" : "000000";
        for (int i = 0; i < 10; i++) {
            assertThat(verifyEmail(EMAIL, wrong).errorCode()).isEqualTo("INVALID_CODE");
        }

        assertRateLimited(verifyEmail(EMAIL, latestCode(EMAIL)));

        clock.advance(Duration.ofMinutes(16));
        assertThat(resend(EMAIL).value("$.errors")).isNull();
        assertThat(verifyEmail(EMAIL, latestCode(EMAIL)).value("$.errors")).isNull();
    }

    @Test
    void passwordResetCodeAttemptsAreLimitedToo_BR16_12() {
        settings.set(Settings.AUTH_CODE_MAX_ATTEMPTS, 1000, null);
        registerVerified(USERNAME, EMAIL);
        clock.advance(Duration.ofSeconds(61));
        requestReset(EMAIL);
        for (int i = 0; i < 10; i++) {
            assertThat(resetPassword(EMAIL, "000000".equals(latestCode(EMAIL)) ? "111111" : "000000", NEW_PASSWORD)
                    .errorCode()).isEqualTo("INVALID_CODE");
        }

        assertRateLimited(resetPassword(EMAIL, latestCode(EMAIL), NEW_PASSWORD));
    }

    @Test
    void codeEmailRequestsPerEmailAreCappedPerHourEvenWithoutAnAccount_BR16_12() {
        settings.set(Settings.AUTH_CODE_RESEND_COOLDOWN_SECONDS, 1, null);
        for (int i = 0; i < 5; i++) {
            assertThat(requestReset("nobody@example.com").value("$.errors")).as("request %d", i).isNull();
            clock.advance(Duration.ofSeconds(2));
        }

        assertRateLimited(requestReset("nobody@example.com"));
        // Another email and the other purpose are not affected.
        assertThat(requestReset("someone@example.com").value("$.errors")).isNull();
        assertThat(resend("nobody@example.com").value("$.errors")).isNull();

        clock.advance(Duration.ofHours(1));
        assertThat(requestReset("nobody@example.com").value("$.errors")).isNull();
    }

    @Test
    void theEmailAndUsernameFormsOfOneAccountShareOneBudget_BR16_12() {
        registerVerified(USERNAME, EMAIL);
        for (int i = 0; i < 5; i++) {
            assertThat(login(EMAIL, "Wrong1Password").errorCode()).isEqualTo("INVALID_CREDENTIALS");
            assertThat(login(USERNAME, "Wrong1Password").errorCode()).isEqualTo("INVALID_CREDENTIALS");
        }

        assertRateLimited(login(EMAIL, PASSWORD));
        assertRateLimited(login(USERNAME, PASSWORD));

        clock.advance(Duration.ofMinutes(16));
        assertThat(login(EMAIL, PASSWORD).value("$.errors")).isNull();
    }

    @Test
    void aConcurrentBurstOfWrongPasswordsNeverExceedsTheBudget_BR16_12() throws Exception {
        registerVerified(USERNAME, EMAIL);
        int threads = 24;
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(threads);
        java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
        java.util.List<java.util.concurrent.Future<GraphQlResponse>> results = new java.util.ArrayList<>();
        for (int i = 0; i < threads; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return login(USERNAME, "Wrong1Password");
            }));
        }
        start.countDown();
        int invalid = 0;
        int limited = 0;
        for (java.util.concurrent.Future<GraphQlResponse> result : results) {
            String code = result.get().errorCode();
            if (code.equals("INVALID_CREDENTIALS")) {
                invalid++;
            } else if (code.equals("RATE_LIMITED")) {
                limited++;
            }
        }
        pool.shutdown();

        // Exactly the budget of 10 reached the password check; the other 14 were stopped before it.
        assertThat(invalid).isEqualTo(10);
        assertThat(limited).isEqualTo(threads - 10);
    }

    @Test
    void registrationsPerAddressAreLimited_BR16_12() {
        for (int i = 0; i < 10; i++) {
            assertThat(register("user" + i, "user" + i + "@example.com", PASSWORD).value("$.errors"))
                    .as("registration %d", i).isNull();
        }

        assertRateLimited(register("user10", "user10@example.com", PASSWORD));

        clock.advance(Duration.ofHours(1).plusSeconds(1));
        assertThat(register("user10", "user10@example.com", PASSWORD).value("$.errors")).isNull();
    }

    @Test
    void wrongCurrentPasswordsAtChangeAndDeleteAreLimitedPerAccount_BR16_12() {
        Session session = registerVerified(USERNAME, EMAIL);
        for (int i = 0; i < 10; i++) {
            assertThat(deleteAccount("Wrong1Password", session.accessToken()).errorCode())
                    .isEqualTo("INVALID_CREDENTIALS");
        }

        assertRateLimited(changePassword(PASSWORD, NEW_PASSWORD, session.accessToken()));
        assertRateLimited(deleteAccount(PASSWORD, session.accessToken()));

        clock.advance(Duration.ofMinutes(16));
        Session renewed = sessionOf(refresh(session.refreshToken()), "refreshSession");
        assertThat(changePassword(PASSWORD, NEW_PASSWORD, renewed.accessToken()).value("$.errors")).isNull();
    }
}
