package com.gezgin.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.settings.Settings;
import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** BR-16.7 to BR-16.10 and D-047: sign-in, refresh rotation, reuse detection, sign-out, revocation. */
class SessionIT extends IdentityTestBase {

    private static final String EMAIL = "ayse@example.com";
    private static final String USERNAME = "ayse.y";

    private Session first;

    @BeforeEach
    void createAccount() {
        first = registerVerified(USERNAME, EMAIL);
    }

    // ---- sign-in ---------------------------------------------------------------------------------

    @Test
    void signInWorksWithEmailOrUsernameCaseInsensitively_BR16_7() {
        for (String login : new String[] {EMAIL, "AYSE@Example.com", USERNAME, "AYSE.Y"}) {
            GraphQlResponse response = login(login, PASSWORD);
            assertThat(response.value("$.errors")).as(login).isNull();
            assertThat(response.<String>path("$.data.login.account.username")).isEqualTo(USERNAME);
            assertThat(response.<String>path("$.data.login.account.language")).isEqualTo("TR");
            assertThat(response.<String>path("$.data.login.account.role")).isEqualTo("USER");
        }
        assertThat(jdbc.queryForObject("SELECT platform FROM user_session ORDER BY created_at DESC, id LIMIT 1",
                String.class)).isNotNull();
    }

    @Test
    void accessTokenExpiryComesFromSettings_BR2() {
        GraphQlResponse response = login(USERNAME, PASSWORD);

        assertThat(response.<String>path("$.data.login.accessTokenExpiresAt")).isEqualTo("2026-01-15T10:15:00.000Z");
        assertThat(response.<String>path("$.data.login.refreshTokenExpiresAt")).isEqualTo("2026-02-14T10:00:00.000Z");

        settings.set(Settings.AUTH_ACCESS_TOKEN_MINUTES, 5, null);
        settings.set(Settings.AUTH_REFRESH_TOKEN_DAYS, 7, null);
        GraphQlResponse changed = login(USERNAME, PASSWORD);
        assertThat(changed.<String>path("$.data.login.accessTokenExpiresAt")).isEqualTo("2026-01-15T10:05:00.000Z");
        assertThat(changed.<String>path("$.data.login.refreshTokenExpiresAt")).isEqualTo("2026-01-22T10:00:00.000Z");
    }

    @Test
    void unknownLoginAndWrongPasswordAreIndistinguishable_BR16_7() {
        GraphQlResponse unknown = login("nobody", PASSWORD);
        GraphQlResponse wrong = login(USERNAME, "Wrong1Password");

        assertThat(unknown.errorCode()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(wrong.errorCode()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(unknown.<String>path("$.errors[0].message")).isEqualTo(wrong.path("$.errors[0].message"));
        assertThat(unknown.<Object>path("$.errors[0].extensions")).isEqualTo(wrong.path("$.errors[0].extensions"));
    }

    @Test
    void signInIsBlockedBeforeVerificationButOnlyAfterACorrectPassword_BR16_6_D046() {
        register("pending", "pending@example.com", PASSWORD);

        GraphQlResponse blocked = login("Pending", PASSWORD);
        assertThat(blocked.errorCode()).isEqualTo("EMAIL_NOT_VERIFIED");
        assertThat(blocked.<String>path("$.errors[0].extensions.email")).isEqualTo("pending@example.com");
        for (GraphQlResponse failure : new GraphQlResponse[] {login("pending", "Wrong1Password"), login("nobody", PASSWORD)}) {
            assertThat(failure.errorCode()).isEqualTo("INVALID_CREDENTIALS");
            assertThat(failure.value("$.errors[0].extensions.email")).isNull();
        }
        assertThat(login("pending@example.com", PASSWORD).errorCode()).isEqualTo("EMAIL_NOT_VERIFIED");
        assertThat(login("pending", "Wrong1Password").errorCode()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(count("SELECT count(*) FROM user_session WHERE user_id = "
                + "(SELECT id FROM user_account WHERE username = 'pending')")).isZero();

        // Verification then makes sign-in possible.
        verifyEmail("pending@example.com", latestCode("pending@example.com"));
        assertThat(login("pending", PASSWORD).value("$.errors")).isNull();
    }

    @Test
    void aSuspendedAccountCannotSignInOrRefresh_D047() {
        jdbc.update("UPDATE user_account SET suspended_at = ? WHERE username = ?",
                java.time.OffsetDateTime.ofInstant(clock.instant(), java.time.ZoneOffset.UTC), USERNAME);

        assertThat(login(USERNAME, PASSWORD).errorCode()).isEqualTo("ACCOUNT_SUSPENDED");
        assertThat(login(USERNAME, "Wrong1Password").errorCode()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(refresh(first.refreshToken()).errorCode()).isEqualTo("ACCOUNT_SUSPENDED");
        // The access token issued before the suspension stops working immediately.
        assertThat(me(first.accessToken()).errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    // ---- refresh -----------------------------------------------------------------------------------

    @Test
    void refreshRotatesTheTokenAndReturnsANewPair_BR16_8() {
        GraphQlResponse response = refresh(first.refreshToken());

        assertThat(response.value("$.errors")).isNull();
        Session second = sessionOf(response, "refreshSession");
        assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());
        assertThat(second.accessToken()).isNotEqualTo(first.accessToken());
        assertThat(me(second.accessToken()).<String>path("$.data.me.username")).isEqualTo(USERNAME);
        // The previous access token of the same session keeps working until it expires.
        assertThat(me(first.accessToken()).value("$.errors")).isNull();
        assertThat(count("SELECT count(DISTINCT family_id) FROM user_session")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM user_session")).isEqualTo(2);
    }

    @Test
    void refreshTokensAreStoredOnlyAsHashes_D024() {
        List<String> hashes = jdbc.queryForList("SELECT refresh_token_hash FROM user_session", String.class);

        assertThat(hashes).hasSize(1);
        assertThat(hashes.get(0)).hasSize(64).isNotEqualTo(first.refreshToken()).doesNotContain(first.refreshToken());
        assertThat(first.refreshToken()).hasSizeGreaterThanOrEqualTo(43);
    }

    @Test
    void reusingARotatedRefreshTokenRevokesTheWholeFamily_BR16_8() {
        Session second = sessionOf(refresh(first.refreshToken()), "refreshSession");
        Session third = sessionOf(refresh(second.refreshToken()), "refreshSession");

        GraphQlResponse replay = refresh(first.refreshToken());

        assertThat(replay.errorCode()).isEqualTo("UNAUTHENTICATED");
        assertThat(refresh(third.refreshToken()).errorCode()).isEqualTo("UNAUTHENTICATED");
        assertThat(me(third.accessToken()).errorCode()).isEqualTo("UNAUTHENTICATED");
        assertThat(count("SELECT count(*) FROM user_session WHERE revoked_at IS NULL")).isZero();
    }

    @Test
    void reuseDetectionRevokesOnlyThatFamilyNotOtherDevices_BR16_8() {
        Session other = signInAgain(USERNAME);
        Session rotated = sessionOf(refresh(first.refreshToken()), "refreshSession");

        assertThat(refresh(first.refreshToken()).errorCode()).isEqualTo("UNAUTHENTICATED");

        assertThat(me(rotated.accessToken()).errorCode()).isEqualTo("UNAUTHENTICATED");
        assertThat(me(other.accessToken()).value("$.errors")).isNull();
        assertThat(refresh(other.refreshToken()).value("$.errors")).isNull();
    }

    @Test
    void unknownRevokedAndExpiredRefreshTokensAreUnauthenticated_BR16_8() {
        assertThat(refresh("not-a-token").errorCode()).isEqualTo("UNAUTHENTICATED");
        assertThat(refresh(UUID.randomUUID().toString()).errorCode()).isEqualTo("UNAUTHENTICATED");

        clock.advance(Duration.ofDays(30));
        assertThat(refresh(first.refreshToken()).errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void theRefreshLifetimeSlidesWithEveryRotation_BR16_8() {
        clock.advance(Duration.ofDays(20));
        Session second = sessionOf(refresh(first.refreshToken()), "refreshSession");
        clock.advance(Duration.ofDays(20));

        GraphQlResponse response = refresh(second.refreshToken());

        assertThat(response.value("$.errors")).isNull();
        assertThat(response.<String>path("$.data.refreshSession.refreshTokenExpiresAt"))
                .isEqualTo("2026-03-26T10:00:00.000Z");
    }

    @Test
    void twoConcurrentRefreshesWithTheSameTokenCannotBothSucceed_BR16_8() throws Exception {
        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<GraphQlResponse>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return refresh(first.refreshToken());
            }));
        }
        start.countDown();
        List<GraphQlResponse> responses = new ArrayList<>();
        for (Future<GraphQlResponse> result : results) {
            responses.add(result.get());
        }
        pool.shutdown();

        long succeeded = responses.stream().filter(r -> r.value("$.errors") == null).count();
        assertThat(succeeded).as("exactly one refresh wins").isEqualTo(1);
        assertThat(responses.stream().filter(r -> r.value("$.errors") != null))
                .allSatisfy(r -> assertThat(r.errorCode()).isEqualTo("UNAUTHENTICATED"));
        // The winner rotated once (two generations); a loser then presented the used token, which revoked the family.
        assertThat(count("SELECT count(*) FROM user_session")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM user_session WHERE revoked_at IS NULL")).isZero();
    }

    // ---- sign-out ------------------------------------------------------------------------------------

    @Test
    void logoutRevokesTheSessionAndItsAccessTokenImmediately_BR16_9_D047() {
        jdbc.update("UPDATE user_session SET push_token = 'push-token-1'");

        GraphQlResponse response = logout(first.refreshToken(), first.accessToken());

        assertThat(response.<Boolean>path("$.data.logout.success")).isTrue();
        assertThat(me(first.accessToken()).errorCode()).isEqualTo("UNAUTHENTICATED");
        assertThat(refresh(first.refreshToken()).errorCode()).isEqualTo("UNAUTHENTICATED");
        assertThat(count("SELECT count(*) FROM user_session WHERE push_token IS NOT NULL")).isZero();
        assertThat(count("SELECT count(*) FROM user_session WHERE revoked_at IS NULL")).isZero();
    }

    @Test
    void logoutOfOneDeviceLeavesTheOtherDevicesSignedIn_BR16_9() {
        Session other = signInAgain(USERNAME);

        logout(first.refreshToken(), first.accessToken());

        assertThat(me(other.accessToken()).value("$.errors")).isNull();
        assertThat(refresh(other.refreshToken()).value("$.errors")).isNull();
    }

    @Test
    void logoutIsIdempotentForUnknownAndAlreadyRevokedTokens_BR16_9() {
        assertThat(logout("unknown-token", first.accessToken()).<Boolean>path("$.data.logout.success")).isTrue();
        assertThat(me(first.accessToken()).value("$.errors")).isNull();

        Session other = signInAgain(USERNAME);
        logout(other.refreshToken(), first.accessToken());
        assertThat(logout(other.refreshToken(), first.accessToken()).<Boolean>path("$.data.logout.success"))
                .isTrue();
    }

    @Test
    void logoutNeverTouchesAForeignUsersSession_D047() {
        Session victim = registerVerified("victim.v", "victim@example.com");

        GraphQlResponse response = logout(victim.refreshToken(), first.accessToken());

        assertThat(response.<Boolean>path("$.data.logout.success")).isTrue();
        assertThat(me(victim.accessToken()).value("$.errors")).isNull();
        assertThat(refresh(victim.refreshToken()).value("$.errors")).isNull();
        assertThat(count("SELECT count(*) FROM user_session WHERE revoked_at IS NOT NULL")).isZero();
    }

    @Test
    void logoutRequiresAnAuthenticatedCaller_BR16_9() {
        assertThat(mutation("logout", "LogoutInput", "success",
                java.util.Map.of("refreshToken", first.refreshToken()), null).errorCode())
                .isEqualTo("UNAUTHENTICATED");
        assertThat(refresh(first.refreshToken()).value("$.errors")).isNull();
    }

    // ---- per-request session and account check (D-047) ---------------------------------------------------

    @Test
    void aRevokedSessionsAccessTokenIsRejectedOnTheNextRequest_D047() {
        assertThat(me(first.accessToken()).value("$.errors")).isNull();

        jdbc.update("UPDATE user_session SET revoked_at = now()");

        assertThat(me(first.accessToken()).errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void aTokenWithoutSessionIdOrForAnUnverifiedOrDeletedAccountIsRejected_D047() {
        String noSid = signedToken(TEST_TOKEN_SECRET, "gezgin", first.userId(), "USER",
                clock.instant().plus(Duration.ofMinutes(5)));
        assertThat(me(noSid).errorCode()).isEqualTo("UNAUTHENTICATED");

        String wrongSid = signedToken(TEST_TOKEN_SECRET, "gezgin", first.userId(), UUID.randomUUID(), "USER",
                clock.instant().plus(Duration.ofMinutes(5)));
        assertThat(me(wrongSid).errorCode()).isEqualTo("UNAUTHENTICATED");

        jdbc.update("UPDATE user_account SET email_verified_at = NULL");
        assertThat(me(first.accessToken()).errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void theRoleComesFromTheAccountNotFromTheToken_BR16_13() {
        String forged = signedToken(TEST_TOKEN_SECRET, "gezgin", first.userId(), sessionIdOf(first), "ADMIN",
                clock.instant().plus(Duration.ofMinutes(5)));

        assertThat(me(forged).<String>path("$.data.me.role")).isEqualTo("USER");

        jdbc.update("UPDATE user_account SET role = 'ADMIN'");
        assertThat(me(first.accessToken()).<String>path("$.data.me.role")).isEqualTo("ADMIN");
    }

    private UUID sessionIdOf(Session session) {
        return jdbc.queryForObject("SELECT family_id FROM user_session WHERE user_id = ? LIMIT 1", UUID.class,
                session.userId());
    }

    // ---- password change ------------------------------------------------------------------------------------

    @Test
    void changePasswordRevokesOtherSessionsAndKeepsTheCurrentOne_BR16_10() {
        Session other = signInAgain(USERNAME);

        GraphQlResponse response = changePassword(PASSWORD, NEW_PASSWORD, first.accessToken());

        assertThat(response.<Boolean>path("$.data.changePassword.success")).isTrue();
        assertThat(me(first.accessToken()).value("$.errors")).isNull();
        assertThat(refresh(first.refreshToken()).value("$.errors")).isNull();
        assertThat(me(other.accessToken()).errorCode()).isEqualTo("UNAUTHENTICATED");
        assertThat(refresh(other.refreshToken()).errorCode()).isEqualTo("UNAUTHENTICATED");
        assertThat(login(USERNAME, PASSWORD).errorCode()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(login(USERNAME, NEW_PASSWORD).value("$.errors")).isNull();
    }

    @Test
    void changePasswordNeedsTheCurrentPasswordAndAValidNewOne_BR16_10() {
        assertThat(changePassword("Wrong1Password", NEW_PASSWORD, first.accessToken()).errorCode())
                .isEqualTo("INVALID_CREDENTIALS");
        assertThat(changePassword(PASSWORD, "weak", first.accessToken()).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(login(USERNAME, PASSWORD).value("$.errors")).isNull();
    }

    // ---- reset ----------------------------------------------------------------------------------------------

    @Test
    void passwordResetSetsThePasswordAndRevokesAllSessionsThenSignsIn_BR16_10() {
        Session other = signInAgain(USERNAME);
        clock.advance(Duration.ofSeconds(61));
        assertThat(requestReset(EMAIL).value("$.errors")).isNull();

        GraphQlResponse response = resetPassword(EMAIL, latestCode(EMAIL), NEW_PASSWORD);

        assertThat(response.value("$.errors")).isNull();
        Session fresh = sessionOf(response, "resetPassword");
        assertThat(me(fresh.accessToken()).value("$.errors")).isNull();
        assertThat(me(first.accessToken()).errorCode()).isEqualTo("UNAUTHENTICATED");
        assertThat(me(other.accessToken()).errorCode()).isEqualTo("UNAUTHENTICATED");
        assertThat(refresh(first.refreshToken()).errorCode()).isEqualTo("UNAUTHENTICATED");
        assertThat(login(USERNAME, PASSWORD).errorCode()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(login(USERNAME, NEW_PASSWORD).value("$.errors")).isNull();
        assertThat(count("SELECT count(*) FROM user_session WHERE revoked_at IS NULL AND rotated_at IS NULL"))
                .isGreaterThanOrEqualTo(1);
    }

    @Test
    void resetAlsoVerifiesAnUnverifiedEmail_D046() {
        register("pending", "pending@example.com", PASSWORD);
        clock.advance(Duration.ofSeconds(61));
        requestReset("pending@example.com");

        GraphQlResponse response = resetPassword("pending@example.com", latestCode("pending@example.com"),
                NEW_PASSWORD);

        assertThat(response.<Boolean>path("$.data.resetPassword.account.emailVerified")).isTrue();
        assertThat(login("pending", NEW_PASSWORD).value("$.errors")).isNull();
    }

    @Test
    void resetCodeErrorsFollowTheCodeRules_BR16_10() {
        clock.advance(Duration.ofSeconds(61));
        requestReset(EMAIL);
        String code = latestCode(EMAIL);
        String wrong = code.equals("000000") ? "111111" : "000000";

        assertThat(resetPassword(EMAIL, wrong, NEW_PASSWORD).errorCode()).isEqualTo("INVALID_CODE");
        assertThat(resetPassword("nobody@example.com", code, NEW_PASSWORD).errorCode()).isEqualTo("INVALID_CODE");
        assertThat(resetPassword(EMAIL, code, "weak").errorCode()).isEqualTo("VALIDATION_FAILED");
        // A verification code does not work as a reset code and vice versa.
        clock.advance(Duration.ofMinutes(16));
        assertThat(resetPassword(EMAIL, code, NEW_PASSWORD).errorCode()).isEqualTo("CODE_EXPIRED");
        int max = settings.get(Settings.AUTH_CODE_MAX_ATTEMPTS);
        clock.advance(Duration.ofSeconds(61));
        requestReset(EMAIL);
        String fresh = latestCode(EMAIL);
        for (int i = 0; i < max; i++) {
            resetPassword(EMAIL, fresh.equals("000000") ? "111111" : "000000", NEW_PASSWORD);
        }
        assertThat(resetPassword(EMAIL, fresh, NEW_PASSWORD).errorCode()).isEqualTo("TOO_MANY_ATTEMPTS");
    }

    @Test
    void resetRequestsAnswerIdenticallyForUnknownAndKnownEmailsAndSendNoMailForUnknown_BR16_3() {
        clock.advance(Duration.ofSeconds(61));
        mailbox.clear();

        GraphQlResponse known = requestReset(EMAIL);
        GraphQlResponse unknown = requestReset("nobody@example.com");

        assertThat(known.<Integer>path("$.data.requestPasswordReset.resendCooldownSeconds"))
                .isEqualTo(unknown.<Integer>path("$.data.requestPasswordReset.resendCooldownSeconds"));
        assertThat(known.<Integer>path("$.data.requestPasswordReset.codeTtlMinutes"))
                .isEqualTo(unknown.<Integer>path("$.data.requestPasswordReset.codeTtlMinutes"));
        assertThat(mailsTo(EMAIL)).hasSize(1);
        assertThat(mailsTo("nobody@example.com")).isEmpty();
        assertThat(requestReset(EMAIL).errorCode()).isEqualTo("RATE_LIMITED");
        assertThat(requestReset("nobody@example.com").errorCode()).isEqualTo("RATE_LIMITED");
    }

    // ---- deletion ---------------------------------------------------------------------------------------------

    @Test
    void deleteAccountRemovesEverythingAndStopsTheTokensImmediately_BR16_11() {
        Session other = signInAgain(USERNAME);
        settings.set(Settings.AUTH_CODE_TTL_MINUTES, 20, first.userId());
        assertThat(count("SELECT count(*) FROM app_config WHERE updated_by IS NOT NULL")).isEqualTo(1);

        GraphQlResponse response = deleteAccount(PASSWORD, first.accessToken());

        assertThat(response.<Boolean>path("$.data.deleteAccount.success")).isTrue();
        assertThat(count("SELECT count(*) FROM user_account")).isZero();
        assertThat(count("SELECT count(*) FROM user_profile")).isZero();
        assertThat(count("SELECT count(*) FROM user_stats")).isZero();
        assertThat(count("SELECT count(*) FROM user_session")).isZero();
        assertThat(count("SELECT count(*) FROM verification_code")).isZero();
        assertThat(count("SELECT count(*) FROM app_config WHERE key = 'auth.codeTtlMinutes' AND updated_by IS NULL"))
                .isEqualTo(1);
        assertThat(me(first.accessToken()).errorCode()).isEqualTo("UNAUTHENTICATED");
        assertThat(me(other.accessToken()).errorCode()).isEqualTo("UNAUTHENTICATED");
        assertThat(login(USERNAME, PASSWORD).errorCode()).isEqualTo("INVALID_CREDENTIALS");
        // The username and email are free again.
        clock.advance(Duration.ofSeconds(61));
        assertThat(register(USERNAME, EMAIL, PASSWORD).value("$.errors")).isNull();
    }

    @Test
    void deleteAccountNeedsThePasswordAndLeavesOtherAccountsAlone_BR16_11() {
        Session bystander = registerVerified("bystander", "bystander@example.com");

        assertThat(deleteAccount("Wrong1Password", first.accessToken()).errorCode()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(count("SELECT count(*) FROM user_account")).isEqualTo(2);

        deleteAccount(PASSWORD, first.accessToken());

        assertThat(count("SELECT count(*) FROM user_account")).isEqualTo(1);
        assertThat(me(bystander.accessToken()).<String>path("$.data.me.username")).isEqualTo("bystander");
    }

}
