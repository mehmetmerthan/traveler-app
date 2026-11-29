package com.gezgin.social;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/**
 * The social graph under concurrent requests (BR-12.5, BR-22.2): duplicates cannot double-apply, counters always equal
 * the rows, and a privacy switch, a block or a deletion racing a follow leaves a consistent graph and no error.
 */
class SocialConcurrencyIT extends SocialTestBase {

    private static final int THREADS = 16;
    private static final String PASSWORD = "Passw0rd!x";
    private static final String PASSWORD_HASH =
            org.springframework.security.crypto.argon2.Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8().encode(PASSWORD);

    /** Runs the tasks at the same moment on separate threads and returns their answers. */
    private <T> List<T> together(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        try {
            CountDownLatch ready = new CountDownLatch(tasks.size());
            CountDownLatch go = new CountDownLatch(1);
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return task.call();
                }));
            }
            assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(120, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private void assertNoServerErrors(List<GraphQlResponse> responses) {
        for (GraphQlResponse response : responses) {
            assertThat(response.errorCodeOrNull()).as(response.body()).isNotIn("INTERNAL_ERROR");
        }
    }

    @Test
    void manyIdenticalFollowsOfAPublicAccountMakeOneFollowAndCountOnce_BR22_2() throws Exception {
        TestUser alice = createSignedInUser();
        TestUser bob = createSignedInUser();
        List<Callable<GraphQlResponse>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            tasks.add(() -> follow(alice, bob));
        }

        List<GraphQlResponse> responses = together(tasks);

        responses.forEach(response -> assertThat(response.value("$.errors")).as(response.body()).isNull());
        assertThat(count("SELECT count(*) FROM user_follow")).isEqualTo(1);
        assertThat(followers(bob)).isEqualTo(1);
        assertThat(following(alice)).isEqualTo(1);
        assertThat(events.follows).hasSize(1);
    }

    @Test
    void manyIdenticalRequestsToAPrivateAccountMakeOneRequest_BR22_2() throws Exception {
        TestUser alice = createSignedInUser();
        TestUser bob = privateUser();
        List<Callable<GraphQlResponse>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            tasks.add(() -> follow(alice, bob));
        }

        together(tasks).forEach(response -> assertThat(response.value("$.errors")).as(response.body()).isNull());

        assertThat(count("SELECT count(*) FROM follow_request")).isEqualTo(1);
        assertThat(events.requests).hasSize(1);
    }

    @Test
    void manyUsersFollowingAndUnfollowingOneAccountKeepTheCountersExact_BR12_5() throws Exception {
        TestUser target = createSignedInUser();
        List<TestUser> users = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            users.add(createSignedInUser());
        }
        // Everyone follows, half of them also unfollow at once, and some call each operation twice.
        List<Callable<GraphQlResponse>> tasks = new ArrayList<>();
        for (int i = 0; i < users.size(); i++) {
            TestUser user = users.get(i);
            tasks.add(() -> follow(user, target));
            tasks.add(() -> follow(user, target));
            if (i % 2 == 0) {
                tasks.add(() -> unfollow(user, target));
            }
        }

        List<GraphQlResponse> responses = together(tasks);

        assertNoServerErrors(responses);
        assertCountersMatchTheFollows();
        assertThat(followers(target)).isEqualTo(count("SELECT count(*) FROM user_follow WHERE followee_id = ?", target.id()));
        // Whatever the interleaving, the stored counters equal the rows; unfollow after follow ends with at most all.
        assertThat(followers(target)).isBetween(THREADS / 2, THREADS);
    }

    @Test
    void followingEachOtherAtTheSameTimeDoesNotDeadlockAndCountsBoth_BR12_5() throws Exception {
        List<TestUser> users = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            users.add(createSignedInUser());
        }
        List<Callable<GraphQlResponse>> tasks = new ArrayList<>();
        for (TestUser a : users) {
            for (TestUser b : users) {
                if (a != b) {
                    tasks.add(() -> follow(a, b));
                }
            }
        }

        List<GraphQlResponse> responses = together(tasks);

        responses.forEach(response -> assertThat(response.value("$.errors")).as(response.body()).isNull());
        assertThat(count("SELECT count(*) FROM user_follow")).isEqualTo(30);
        users.forEach(user -> {
            assertThat(followers(user)).isEqualTo(5);
            assertThat(following(user)).isEqualTo(5);
        });
    }

    @Test
    void aPrivacySwitchRacingRequestsLeavesNoPendingRequestAndCorrectCounters_BR12_6() throws Exception {
        TestUser owner = privateUser();
        List<TestUser> requesters = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            requesters.add(createSignedInUser());
            // Half of them asked before the switch.
            if (i % 2 == 0) {
                follow(requesters.get(i), owner);
            }
        }
        List<Callable<GraphQlResponse>> tasks = new ArrayList<>();
        tasks.add(() -> setPrivacy(owner, false));
        for (TestUser requester : requesters) {
            tasks.add(() -> follow(requester, owner));
        }

        List<GraphQlResponse> responses = together(tasks);

        assertNoServerErrors(responses);
        responses.forEach(response -> assertThat(response.value("$.errors")).as(response.body()).isNull());
        // The account is public now: every requester either followed after the switch or was accepted by it.
        assertThat(count("SELECT count(*) FROM follow_request")).isZero();
        assertThat(count("SELECT count(*) FROM user_follow WHERE followee_id = ?", owner.id())).isEqualTo(THREADS);
        assertThat(followers(owner)).isEqualTo(THREADS);
        assertCountersMatchTheFollows();
    }

    @Test
    void aBlockRacingFollowsLeavesNoFollowBetweenTheBlockedPair_BR12_9() throws Exception {
        TestUser alice = createSignedInUser();
        TestUser bob = createSignedInUser();
        List<Callable<GraphQlResponse>> tasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            tasks.add(() -> follow(alice, bob));
            tasks.add(() -> follow(bob, alice));
        }
        tasks.add(() -> block(alice, bob));

        List<GraphQlResponse> responses = together(tasks);

        assertNoServerErrors(responses);
        assertThat(blocked(alice, bob)).isTrue();
        assertThat(count("SELECT count(*) FROM user_follow")).as("no follow survives a block").isZero();
        assertThat(count("SELECT count(*) FROM follow_request")).isZero();
        assertCountersMatchTheFollows();
    }

    @Test
    void acceptRacingCancelEndsInOneConsistentState_BR12_3() throws Exception {
        TestUser owner = privateUser();
        List<TestUser> requesters = new ArrayList<>();
        List<Callable<GraphQlResponse>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            TestUser requester = createSignedInUser();
            requesters.add(requester);
            follow(requester, owner);
            tasks.add(() -> accept(owner, requester));
            tasks.add(() -> cancel(requester, owner));
        }

        List<GraphQlResponse> responses = together(tasks);

        assertNoServerErrors(responses);
        assertThat(count("SELECT count(*) FROM follow_request")).isZero();
        for (TestUser requester : requesters) {
            // Accept won (a follow) or cancel won (nothing); never both, never a request.
            assertThat(requested(requester, owner)).isFalse();
        }
        assertCountersMatchTheFollows();
        assertThat(events.accepted).hasSize(count("SELECT count(*) FROM user_follow"));
    }

    @Test
    void anAccountDeletionRacingFollowsAndUnfollowsOfItsFollowsLeavesCorrectCounters_BR16_11() throws Exception {
        for (int round = 0; round < 5; round++) {
            TestUser leaving = createSignedInUser();
            TestUser other = createSignedInUser();
            TestUser third = createSignedInUser();
            arrangeFollow(leaving, other);
            arrangeFollow(other, leaving);
            arrangeFollow(third, leaving);
            List<Callable<GraphQlResponse>> tasks = new ArrayList<>();
            tasks.add(() -> deleteAccountRaw(leaving));
            for (int i = 0; i < 4; i++) {
                tasks.add(() -> follow(other, leaving));
                tasks.add(() -> unfollow(other, leaving));
                tasks.add(() -> follow(leaving, other));
                tasks.add(() -> unfollow(third, leaving));
                tasks.add(() -> follow(third, other));
            }

            List<GraphQlResponse> responses = together(tasks);

            assertNoServerErrors(responses);
            assertThat(count("SELECT count(*) FROM user_account WHERE id = ?", leaving.id())).isZero();
            assertThat(count("SELECT count(*) FROM user_follow WHERE follower_id = ? OR followee_id = ?", leaving.id(),
                    leaving.id())).isZero();
            assertCountersMatchTheFollows();
        }
    }

    @Test
    void twoMutuallyFollowingAccountsDeletedAtTheSameTimeDoNotDeadlock_BR16_11() throws Exception {
        for (int round = 0; round < 5; round++) {
            TestUser a = createSignedInUser();
            TestUser b = createSignedInUser();
            TestUser c = createSignedInUser();
            arrangeFollow(a, b);
            arrangeFollow(b, a);
            arrangeFollow(a, c);
            arrangeFollow(c, b);
            arrangeFollow(b, c);

            List<GraphQlResponse> responses = together(List.of(() -> deleteAccountRaw(a), () -> deleteAccountRaw(b)));

            assertNoServerErrors(responses);
            responses.forEach(response -> assertThat(response.value("$.errors")).as(response.body()).isNull());
            assertThat(count("SELECT count(*) FROM user_follow")).isZero();
            assertThat(followers(c)).isZero();
            assertThat(following(c)).isZero();
            assertCountersMatchTheFollows();
        }
    }

    /** Deletes the account through the real operation; test accounts have a stored hash of a known password. */
    private GraphQlResponse deleteAccountRaw(TestUser user) {
        jdbc.update("UPDATE user_account SET password_hash = ? WHERE id = ?", PASSWORD_HASH, user.id());
        return graphql("mutation { deleteAccount(input: { password: \"%s\" }) { success } }".formatted(PASSWORD),
                token(user));
    }
}
