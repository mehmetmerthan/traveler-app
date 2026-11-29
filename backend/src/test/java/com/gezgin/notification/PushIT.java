package com.gezgin.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** Push delivery (BR-15.5, BR-15.6) and device token registration (D-014, P4-01). */
class PushIT extends NotificationTestBase {

    private static final String TOKEN_2 = "ExpoPushToken[second-device-0123456789]";

    private List<String> tokensOf(TestUser user) {
        return jdbc.queryForList("SELECT token FROM push_token WHERE user_id = ? ORDER BY token", String.class, user.id());
    }

    // ---- delivery -----------------------------------------------------------------------------

    @Test
    void aNotificationIsPushedToEveryTokenOfTheRecipientWithTheDocumentedData_BR15_6() {
        TestUser follower = createSignedInUser();
        TestUser followee = createSignedInUser();
        assertThat(register(followee, TOKEN).value("$.errors")).isNull();
        assertThat(register(followee, TOKEN_2).value("$.errors")).isNull();

        follow(follower, followee);

        String id = listedIds(followee).get(0);
        assertThat(pushes.sent).hasSize(2);
        assertThat(pushes.sent.stream().map(PushMessage::token)).containsExactlyInAnyOrder(TOKEN, TOKEN_2);
        PushMessage message = pushes.sent.get(0);
        assertThat(message.data()).containsOnly(Map.entry("notificationId", id), Map.entry("type", "NEW_FOLLOWER"));
        assertThat(message.title()).isEqualTo("Yeni takipçi");
        assertThat(message.body()).isEqualTo("Test seni takip etmeye başladı");
    }

    @Test
    void theTextFollowsTheLanguageOfTheRecipientsAccount_BR15_6() {
        TestUser owner = createSignedInUser();
        TestUser other = createSignedInUser();
        setLanguage(owner, "EN");
        register(owner, TOKEN);
        UUID checkIn = checkIn(owner);

        like(other, checkIn);
        comment(other, checkIn, "a private remark");

        assertThat(pushes.sent.stream().map(PushMessage::title)).containsExactly("New like", "New comment");
        assertThat(pushes.sent.get(0).body()).isEqualTo("Test liked your check-in");
        // A lock screen never shows the comment.
        assertThat(pushes.sent.stream().map(PushMessage::body)).noneMatch(body -> body.contains("private remark"));
    }

    @Test
    void aTypeWhosePreferenceIsOffIsRecordedButNotPushed_BR15_5() {
        TestUser owner = createSignedInUser();
        TestUser other = createSignedInUser();
        register(owner, TOKEN);
        GraphQlResponse off = graphql("""
                mutation { updateNotificationPreference(input: { type: CHECKIN_LIKED, pushEnabled: false })
                  { preferences { type pushEnabled } } }""", token(owner));
        assertThat(off.value("$.errors")).as(off.body()).isNull();
        UUID checkIn = checkIn(owner);

        like(other, checkIn);
        comment(other, checkIn, "hello");

        assertThat(listedTypes(owner)).containsExactlyInAnyOrder("CHECKIN_LIKED", "CHECKIN_COMMENTED");
        assertThat(pushes.sent.stream().map(m -> m.data().get("type"))).containsExactly("CHECKIN_COMMENTED");
    }

    @Test
    void aRecipientWithoutADeviceGetsNoPush() {
        follow(createSignedInUser(), createSignedInUser());

        assertThat(pushes.sent).isEmpty();
    }

    @Test
    void theOtherUsersTokensAreNeverUsed() {
        TestUser follower = createSignedInUser();
        TestUser followee = createSignedInUser();
        register(follower, TOKEN);

        follow(follower, followee);

        assertThat(pushes.sent).isEmpty();
    }

    @Test
    void thePushIsSentOnlyAfterTheBusinessTransactionCommitted_BR15_6() {
        TestUser follower = createSignedInUser();
        TestUser followee = createSignedInUser();
        register(followee, TOKEN);
        AtomicInteger visibleWhenSending = new AtomicInteger(-1);
        pushes.statusOf = token -> {
            // Another connection: it sees the row only when the follow transaction has committed.
            visibleWhenSending.set(count("SELECT count(*) FROM notification WHERE recipient_id = ?", followee.id()));
            return PushOutcome.Status.SENT;
        };

        follow(follower, followee);

        assertThat(visibleWhenSending.get()).isEqualTo(1);
    }

    @Test
    void aFailingSenderNeverFailsOrRollsBackTheBusinessOperation_BR15_6() {
        TestUser owner = createSignedInUser();
        TestUser other = createSignedInUser();
        register(owner, TOKEN);
        pushes.failure = new IllegalStateException("push service down");
        UUID checkIn = checkIn(owner);

        GraphQlResponse like = like(other, checkIn);
        GraphQlResponse comment = comment(other, checkIn, "still stored");
        GraphQlResponse follow = follow(other, owner);

        for (GraphQlResponse response : List.of(like, comment, follow)) {
            assertThat(response.value("$.errors")).as(response.body()).isNull();
        }
        assertThat(count("SELECT count(*) FROM checkin_like WHERE checkin_id = ?", checkIn)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM comment WHERE checkin_id = ?", checkIn)).isEqualTo(1);
        assertThat(listedTypes(owner)).hasSize(3);
        assertThat(tokensOf(owner)).as("a failure does not remove the token").containsExactly(TOKEN);
    }

    @Test
    void aDeviceThatIsNotRegisteredAnymoreLosesItsToken_BR15_6() {
        TestUser follower = createSignedInUser();
        TestUser followee = createSignedInUser();
        register(followee, TOKEN);
        register(followee, TOKEN_2);
        pushes.statusOf = token -> token.equals(TOKEN) ? PushOutcome.Status.DEVICE_NOT_REGISTERED : PushOutcome.Status.SENT;

        follow(follower, followee);

        assertThat(tokensOf(followee)).containsExactly(TOKEN_2);
    }

    // ---- token registration -------------------------------------------------------------------

    @Test
    void registeringIsIdempotentAndStoresOneRowPerDevice_P4_01() {
        TestUser user = createSignedInUser();

        assertThat(register(user, TOKEN).value("$.errors")).isNull();
        assertThat(register(user, TOKEN).value("$.errors")).isNull();

        assertThat(tokensOf(user)).containsExactly(TOKEN);
        assertThat(count("SELECT count(*) FROM push_token")).isEqualTo(1);
    }

    @Test
    void aTokenMovesToTheAccountThatRegistersItLast_P4_01() {
        TestUser first = createSignedInUser();
        TestUser second = createSignedInUser();
        register(first, TOKEN);

        register(second, TOKEN);

        assertThat(tokensOf(first)).isEmpty();
        assertThat(tokensOf(second)).containsExactly(TOKEN);
        // The device now only gets the pushes of the second account.
        follow(createSignedInUser(), first);
        follow(createSignedInUser(), second);
        assertThat(pushes.sent).hasSize(1);
    }

    @Test
    void theTwoDocumentedTokenShapesAreAcceptedAndOthersAreRejected_P4_01() {
        TestUser user = createSignedInUser();

        assertThat(register(user, "ExponentPushToken[abc]").value("$.errors")).isNull();
        assertThat(register(user, "ExpoPushToken[abc]").value("$.errors")).isNull();
        for (String bad : List.of("abc", "ExponentPushToken[]", "ExponentPushToken[a b]", "expopushtoken[abc]",
                "ExponentPushToken[abc", "ExponentPushToken[abc]x", "FCM:abc", "ExponentPushToken[" + "x".repeat(250) + "]")) {
            GraphQlResponse response = register(user, bad);
            assertThat(response.errorCode()).as(bad).isEqualTo("VALIDATION_FAILED");
            assertThat((String) response.path("$.errors[0].extensions.fields[0].field")).isEqualTo("token");
            assertThat((String) response.path("$.errors[0].extensions.fields[0].rule")).isEqualTo("Format");
        }
        assertThat(count("SELECT count(*) FROM push_token")).isEqualTo(2);
    }

    @Test
    void aTokenOf255CharactersIsTheLongestAccepted_P4_01() {
        TestUser user = createSignedInUser();
        String longest = "ExponentPushToken[" + "x".repeat(255 - "ExponentPushToken[]".length()) + "]";
        String tooLong = "ExponentPushToken[" + "x".repeat(256 - "ExponentPushToken[]".length()) + "]";

        assertThat(longest).hasSize(255);
        assertThat(register(user, longest).value("$.errors")).isNull();
        assertThat(register(user, tooLong).errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void unregisteringRemovesOnlyTheCallersOwnTokenAndIsIdempotent_P4_01() {
        TestUser owner = createSignedInUser();
        TestUser other = createSignedInUser();
        register(owner, TOKEN);

        GraphQlResponse byOther = unregister(other, TOKEN);
        assertThat(byOther.value("$.errors")).isNull();
        assertThat(tokensOf(owner)).as("another user's token is left alone").containsExactly(TOKEN);

        assertThat(unregister(owner, TOKEN).value("$.errors")).isNull();
        assertThat(unregister(owner, TOKEN).value("$.errors")).isNull();
        assertThat(unregister(owner, "ExpoPushToken[never-registered]").value("$.errors")).isNull();
        assertThat(tokensOf(owner)).isEmpty();
        assertThat(unregister(owner, "  ").errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void registeringTooOftenIsRateLimited_P4_01() {
        TestUser user = createSignedInUser();
        int allowed = 30;

        for (int i = 0; i < allowed; i++) {
            assertThat(register(user, TOKEN).value("$.errors")).isNull();
        }

        assertThat(register(user, TOKEN).errorCode()).isEqualTo("RATE_LIMITED");
        // Another user is not affected.
        assertThat(register(createSignedInUser(), TOKEN).value("$.errors")).isNull();
    }

    @Test
    void theTokenRemembersTheSessionThatRegisteredIt() {
        TestUser user = createSignedInUser();

        register(user, TOKEN);

        assertThat(jdbc.queryForObject("SELECT session_family_id FROM push_token WHERE token = ?", UUID.class, TOKEN))
                .isEqualTo(user.sessionId());
    }
}
