package com.gezgin.feed;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.settings.Settings;
import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;

/**
 * Likes, comments, check-in deletion and account deletion under concurrent requests (BR-14.1, BR-14.5, BR-16.11, BR-22):
 * the counters on the check-ins always equal a recount of the rows, a duplicate cannot double-apply, the spam limits are
 * exact, and nothing deadlocks or answers INTERNAL_ERROR.
 */
class FeedConcurrencyIT extends FeedTestBase {

    private static final int THREADS = 16;
    private static final String PASSWORD = "Passw0rd!x";
    private static final String PASSWORD_HASH =
            org.springframework.security.crypto.argon2.Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8().encode(PASSWORD);

    /** Deletes the account through the real operation; test accounts have a stored hash of a known password. */
    private GraphQlResponse deleteAccount(TestUser user) {
        jdbc.update("UPDATE user_account SET password_hash = ? WHERE id = ?", PASSWORD_HASH, user.id());
        return graphql("mutation { deleteAccount(input: { password: \"%s\" }) { success } }".formatted(PASSWORD),
                token(user));
    }

    @Test
    void manyLikesAndUnlikesOfOneCheckInKeepTheCounterEqualToTheRows_BR14_1() throws Exception {
        TestUser owner = createSignedInUser();
        UUID checkIn = checkIn(owner);
        List<TestUser> users = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            users.add(createSignedInUser());
        }
        List<Callable<GraphQlResponse>> tasks = new ArrayList<>();
        for (int i = 0; i < users.size(); i++) {
            TestUser user = users.get(i);
            tasks.add(() -> like(user, checkIn));
            tasks.add(() -> like(user, checkIn));
            if (i % 2 == 0) {
                tasks.add(() -> unlike(user, checkIn));
            }
        }

        List<GraphQlResponse> responses = together(tasks);

        assertNoServerErrors(responses);
        assertCountersMatchRows();
        assertThat(count("SELECT like_count FROM checkin WHERE id = ?", checkIn))
                .isEqualTo(count("SELECT count(*) FROM checkin_like WHERE checkin_id = ?", checkIn));
        assertThat(events.liked.size() - events.unliked.size()).isEqualTo(count("SELECT like_count FROM checkin"));
    }

    @Test
    void identicalLikesOfOneUserMakeOneRowOneCountAndOneEvent_BR22_2() throws Exception {
        TestUser owner = createSignedInUser();
        TestUser fan = createSignedInUser();
        UUID checkIn = checkIn(owner);
        List<Callable<GraphQlResponse>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            tasks.add(() -> like(fan, checkIn));
        }

        List<GraphQlResponse> responses = together(tasks);

        responses.forEach(response -> assertThat(response.value("$.errors")).as(response.body()).isNull());
        assertThat(count("SELECT like_count FROM checkin WHERE id = ?", checkIn)).isEqualTo(1);
        assertThat(events.liked).hasSize(1);
        assertCountersMatchRows();
    }

    @Test
    void manyCommentsAndDeletionsKeepTheCounterEqualToTheLiveRows_BR14_5() throws Exception {
        TestUser owner = createSignedInUser();
        UUID checkIn = checkIn(owner);
        List<TestUser> users = new ArrayList<>();
        List<String> existing = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            TestUser user = createSignedInUser();
            users.add(user);
            existing.add(comment(user, checkIn, "before " + i).path("$.data.addComment.comment.id"));
        }
        List<Callable<GraphQlResponse>> tasks = new ArrayList<>();
        for (int i = 0; i < users.size(); i++) {
            TestUser user = users.get(i);
            String own = existing.get(i);
            String bodyOfNew = "new " + i;
            tasks.add(() -> comment(user, checkIn, bodyOfNew));
            tasks.add(() -> deleteComment(user, own));
            tasks.add(() -> deleteComment(owner, own));
            tasks.add(() -> deleteComment(user, own));
        }

        List<GraphQlResponse> responses = together(tasks);

        assertNoServerErrors(responses);
        assertCountersMatchRows();
        assertThat(count("SELECT comment_count FROM checkin WHERE id = ?", checkIn)).isEqualTo(THREADS);
    }

    @Test
    void theSameTextSentManyTimesAtOnceIsStoredOnce_BR14_4() throws Exception {
        TestUser owner = createSignedInUser();
        TestUser author = createSignedInUser();
        UUID checkIn = checkIn(owner);
        List<Callable<GraphQlResponse>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tasks.add(() -> comment(author, checkIn, "exactly the same"));
        }

        List<GraphQlResponse> responses = together(tasks);

        assertNoServerErrors(responses);
        assertThat(responses.stream().filter(r -> r.value("$.errors") == null).count()).isEqualTo(1);
        assertThat(responses.stream().filter(r -> r.value("$.errors") != null)
                .map(r -> (String) r.path("$.errors[0].extensions.fields[0].rule"))).containsOnly("Duplicate");
        assertThat(count("SELECT count(*) FROM comment")).isEqualTo(1);
        assertCountersMatchRows();
    }

    @Test
    void theRateLimitHoldsExactlyUnderConcurrentComments_BR14_4() throws Exception {
        TestUser owner = createSignedInUser();
        TestUser author = createSignedInUser();
        List<UUID> checkIns = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            checkIns.add(checkIn(owner));
        }
        settings.set(Settings.COMMENT_MAX_PER_MINUTE, 3, null);
        List<Callable<GraphQlResponse>> tasks = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            UUID target = checkIns.get(i % 3);
            String body = "c" + i;
            tasks.add(() -> comment(author, target, body));
        }

        List<GraphQlResponse> responses = together(tasks);

        assertNoServerErrors(responses);
        assertThat(count("SELECT count(*) FROM comment WHERE author_id = ?", author.id())).isEqualTo(3);
        assertThat(responses.stream().filter(r -> "RATE_LIMITED".equals(r.errorCodeOrNull())).count()).isEqualTo(6);
        assertCountersMatchRows();
    }

    @Test
    void likesAndCommentsRacingTheDeletionOfTheCheckInKeepTheCountersRight_BR6_7() throws Exception {
        for (int round = 0; round < 4; round++) {
            TestUser owner = createSignedInUser();
            UUID checkIn = checkIn(owner);
            List<Callable<GraphQlResponse>> tasks = new ArrayList<>();
            tasks.add(() -> graphql("mutation { deleteCheckIn(input: { checkInId: \"%s\" }) { success } }"
                    .formatted(checkIn), token(owner)));
            for (int i = 0; i < 8; i++) {
                TestUser fan = createSignedInUser();
                tasks.add(() -> like(fan, checkIn));
                tasks.add(() -> comment(fan, checkIn, "racing"));
            }

            List<GraphQlResponse> responses = together(tasks);

            assertNoServerErrors(responses);
            responses.stream().skip(1).forEach(response -> assertThat(response.errorCodeOrNull())
                    .as(response.body()).isIn((Object) null, "NOT_FOUND"));
            assertCountersMatchRows();
            assertThat(count("SELECT count(*) FROM checkin WHERE id = ? AND deleted_at IS NOT NULL", checkIn)).isEqualTo(1);
        }
    }

    @Test
    void deletingAnAccountRemovesItsLikesAndCommentsAndCorrectsTheCountersOfOthers_BR16_11() {
        TestUser leaving = createSignedInUser();
        TestUser b = createSignedInUser();
        TestUser c = createSignedInUser();
        UUID ofB = checkIn(b);
        UUID ofC = checkIn(c);
        UUID ofLeaving = checkIn(leaving);
        UUID deletedOfB = checkIn(b);
        like(leaving, ofB);
        like(leaving, ofC);
        like(leaving, ofLeaving);
        like(leaving, deletedOfB);
        like(c, ofB);
        like(b, ofLeaving);
        comment(leaving, ofB, "one");
        clock.advance(Duration.ofSeconds(31));
        comment(leaving, ofB, "two");
        String removed = comment(leaving, ofC, "three").path("$.data.addComment.comment.id");
        comment(c, ofB, "from c");
        comment(b, ofLeaving, "to leaving");
        deleteComment(leaving, removed);
        deleteCheckIn(b, deletedOfB);
        assertCountersMatchRows();

        GraphQlResponse response = deleteAccount(leaving);

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat(count("SELECT count(*) FROM checkin_like WHERE user_id = ?", leaving.id())).isZero();
        assertThat(count("SELECT count(*) FROM comment WHERE author_id = ?", leaving.id())).isZero();
        assertThat(count("SELECT count(*) FROM checkin WHERE user_id = ?", leaving.id())).isZero();
        assertThat(count("SELECT like_count FROM checkin WHERE id = ?", ofB)).isEqualTo(1);
        assertThat(count("SELECT comment_count FROM checkin WHERE id = ?", ofB)).isEqualTo(1);
        assertThat(count("SELECT like_count FROM checkin WHERE id = ?", ofC)).isZero();
        assertThat(count("SELECT comment_count FROM checkin WHERE id = ?", ofC)).isZero();
        assertThat(count("SELECT like_count FROM checkin WHERE id = ?", deletedOfB)).isZero();
        assertCountersMatchRows();
        // What the others see afterwards is consistent too.
        assertThat((Integer) graphql("{ checkIn(id: \"%s\") { likeCount commentCount } }".formatted(ofB), token(b))
                .path("$.data.checkIn.likeCount")).isEqualTo(1);
    }

    @Test
    void deletingTheOwnerOfALikedCheckInRemovesItsRowsWithoutTouchingTheLikersCounters_BR16_11() {
        TestUser owner = createSignedInUser();
        TestUser fan = createSignedInUser();
        UUID ofOwner = checkIn(owner);
        UUID ofFan = checkIn(fan);
        like(fan, ofOwner);
        like(owner, ofFan);
        comment(fan, ofOwner, "hi");

        GraphQlResponse response = deleteAccount(owner);

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat(count("SELECT count(*) FROM checkin_like WHERE checkin_id = ?", ofOwner)).isZero();
        assertThat(count("SELECT count(*) FROM comment WHERE checkin_id = ?", ofOwner)).isZero();
        assertThat(count("SELECT like_count FROM checkin WHERE id = ?", ofFan)).isZero();
        assertCountersMatchRows();
    }

    @Test
    void accountDeletionsRacingLikesCommentsAndCheckInDeletesDoNotDeadlockAndKeepTheCounters_BR16_11() throws Exception {
        for (int round = 0; round < 4; round++) {
            TestUser leaving = createSignedInUser();
            TestUser b = createSignedInUser();
            TestUser c = createSignedInUser();
            UUID ofLeaving = checkIn(leaving);
            UUID ofB = checkIn(b);
            UUID ofC = checkIn(c);
            arrangeFollow(b, leaving);
            arrangeFollow(leaving, b);
            arrangeFollow(c, b);
            like(leaving, ofB);
            comment(leaving, ofC, "before");
            like(b, ofLeaving);
            List<Callable<GraphQlResponse>> tasks = new ArrayList<>();
            tasks.add(() -> deleteAccount(leaving));
            for (int i = 0; i < 3; i++) {
                int n = i;
                tasks.add(() -> like(leaving, ofB));
                tasks.add(() -> unlike(leaving, ofC));
                tasks.add(() -> comment(leaving, ofB, "racing " + n));
                tasks.add(() -> like(b, ofLeaving));
                tasks.add(() -> comment(b, ofLeaving, "racing " + n));
                tasks.add(() -> like(c, ofB));
                tasks.add(() -> comment(c, ofB, "racing " + n));
                tasks.add(() -> unlike(c, ofB));
                tasks.add(() -> unlike(b, ofLeaving));
            }
            tasks.add(() -> graphql("mutation { deleteCheckIn(input: { checkInId: \"%s\" }) { success } }"
                    .formatted(ofB), token(b)));
            tasks.add(() -> graphql("mutation { deleteCheckIn(input: { checkInId: \"%s\" }) { success } }"
                    .formatted(ofLeaving), token(leaving)));

            List<GraphQlResponse> responses = together(tasks);

            assertNoServerErrors(responses);
            assertThat(count("SELECT count(*) FROM user_account WHERE id = ?", leaving.id())).isZero();
            assertThat(count("SELECT count(*) FROM checkin_like WHERE user_id = ?", leaving.id())).isZero();
            assertThat(count("SELECT count(*) FROM comment WHERE author_id = ?", leaving.id())).isZero();
            assertCountersMatchRows();
        }
    }

    @Test
    void mutuallyLikingAccountsDeletedAtTheSameTimeDoNotDeadlock_BR16_11() throws Exception {
        for (int round = 0; round < 4; round++) {
            TestUser a = createSignedInUser();
            TestUser b = createSignedInUser();
            TestUser c = createSignedInUser();
            UUID ofA = checkIn(a);
            UUID ofB = checkIn(b);
            UUID ofC = checkIn(c);
            for (TestUser who : List.of(a, b)) {
                like(who, ofA);
                like(who, ofB);
                like(who, ofC);
                clock.advance(Duration.ofSeconds(31));
                comment(who, ofA, "from " + who.id());
                comment(who, ofB, "from " + who.id());
                comment(who, ofC, "from " + who.id());
            }

            List<GraphQlResponse> responses = together(List.of(() -> deleteAccount(a), () -> deleteAccount(b)));

            assertNoServerErrors(responses);
            responses.forEach(response -> assertThat(response.value("$.errors")).as(response.body()).isNull());
            assertThat(count("SELECT like_count FROM checkin WHERE id = ?", ofC)).isZero();
            assertThat(count("SELECT comment_count FROM checkin WHERE id = ?", ofC)).isZero();
            assertCountersMatchRows();
        }
    }
}
