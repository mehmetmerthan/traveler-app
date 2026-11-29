package com.gezgin.social;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.settings.Settings;
import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The follow rate limit of BR-12.2 and BR-2 {@code follow.maxPerHour} (P6-02 finding MAJOR-1, D-088). */
class FollowRateLimitIT extends SocialTestBase {

    private long retryAfter(GraphQlResponse response) {
        return ((Number) response.path("$.errors[0].extensions.retryAfterSeconds")).longValue();
    }

    @Test
    void follows_and_requests_beyond_the_limit_are_rate_limited_and_create_nothing_BR12_2() {
        settings.set(Settings.FOLLOW_MAX_PER_HOUR, 3, null);
        TestUser alice = createSignedInUser();
        TestUser first = createSignedInUser();
        TestUser second = createSignedInUser();
        TestUser privateOne = privateUser();
        TestUser fourth = createSignedInUser();

        assertThat(follow(alice, first).value("$.errors")).isNull();
        assertThat(follow(alice, second).value("$.errors")).isNull();
        assertThat(follow(alice, privateOne).value("$.errors")).isNull(); // a request counts like a follow

        clock.advance(Duration.ofMinutes(10));
        GraphQlResponse limited = follow(alice, fourth);

        assertThat(limited.errorCode()).isEqualTo("RATE_LIMITED");
        assertThat(retryAfter(limited)).isEqualTo(50 * 60);
        assertThat(follows(alice, fourth)).isFalse();
        assertThat(requested(alice, fourth)).isFalse();
        assertThat(following(alice)).isEqualTo(2);
        assertCountersMatchTheFollows();
        // The limit is per user.
        assertThat(follow(fourth, first).value("$.errors")).isNull();
        // After the window the user may follow again.
        clock.advance(Duration.ofMinutes(50));
        assertThat(follow(alice, fourth).value("$.errors")).isNull();
        assertThat(follows(alice, fourth)).isTrue();
    }

    @Test
    void refused_and_no_op_calls_do_not_count_BR12_2() {
        settings.set(Settings.FOLLOW_MAX_PER_HOUR, 2, null);
        TestUser alice = createSignedInUser();
        TestUser bob = createSignedInUser();
        TestUser carol = createSignedInUser();
        TestUser blocker = createSignedInUser();
        TestUser blocked = createSignedInUser();
        TestUser suspended = createSignedInUser();
        suspend(suspended);
        arrangeBlock(blocker, alice);
        arrangeBlock(alice, blocked);

        assertThat(follow(alice, bob).value("$.errors")).isNull();
        for (int i = 0; i < 5; i++) {
            assertThat(follow(alice, bob).value("$.errors")).as("repeat " + i).isNull(); // a no-op
            assertThat(follow(alice, alice).errorCode()).isEqualTo("VALIDATION_FAILED");
            assertThat(follow(alice, blocker).errorCode()).isEqualTo("NOT_FOUND");
            assertThat(follow(alice, blocked).errorCode()).isNotNull();
            assertThat(follow(alice, suspended).errorCode()).isEqualTo("NOT_FOUND");
        }
        GraphQlResponse unknown = graphql(
                "mutation($input: FollowInput!) { follow(input: $input) { user { id } } }",
                java.util.Map.of("input", java.util.Map.of("userId", java.util.UUID.randomUUID().toString())), token(alice));
        assertThat(unknown.errorCode()).isEqualTo("NOT_FOUND");

        // Only one creation was counted, so exactly one more fits.
        assertThat(follow(alice, carol).value("$.errors")).isNull();
        assertThat(follow(alice, createSignedInUser()).errorCode()).isEqualTo("RATE_LIMITED");
        // A no-op repeat is still answered at the limit.
        assertThat(follow(alice, bob).value("$.errors")).isNull();
    }

    @Test
    void a_limit_of_zero_refuses_every_new_follow_but_not_repeats_BR_2() {
        TestUser alice = createSignedInUser();
        TestUser bob = createSignedInUser();
        TestUser carol = createSignedInUser();
        assertThat(follow(alice, bob).value("$.errors")).isNull();
        settings.set(Settings.FOLLOW_MAX_PER_HOUR, 0, null);

        GraphQlResponse limited = follow(alice, carol);

        assertThat(limited.errorCode()).isEqualTo("RATE_LIMITED");
        assertThat(retryAfter(limited)).isEqualTo(3600);
        assertThat(follows(alice, carol)).isFalse();
        assertThat(follow(alice, bob).value("$.errors")).isNull();
    }


    @Test
    void twoParallelFollowsAtLimitMinusOneAdmitExactlyOneAndLeaveNoTraceOfTheRefusedOne_MINORR2() throws Exception {
        settings.set(Settings.FOLLOW_MAX_PER_HOUR, 2, null);
        TestUser alice = createSignedInUser();
        assertThat(follow(alice, createSignedInUser()).value("$.errors")).isNull(); // limit minus one
        TestUser publicTarget = createSignedInUser();
        TestUser privateTarget = privateUser();
        String tokenOfAlice = token(alice);
        java.util.concurrent.CountDownLatch ready = new java.util.concurrent.CountDownLatch(2);
        java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            List<java.util.concurrent.Future<GraphQlResponse>> calls = new java.util.ArrayList<>();
            for (TestUser target : List.of(publicTarget, privateTarget)) {
                calls.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return graphql("mutation($input: FollowInput!) { follow(input: $input) { user { id } } }",
                            Map.of("input", Map.of("userId", target.id().toString())), tokenOfAlice);
                }));
            }
            ready.await();
            go.countDown();
            List<GraphQlResponse> responses = new java.util.ArrayList<>();
            for (java.util.concurrent.Future<GraphQlResponse> call : calls) {
                responses.add(call.get(30, java.util.concurrent.TimeUnit.SECONDS));
            }

            long succeeded = responses.stream().filter(r -> r.value("$.errors") == null).count();
            long limited = responses.stream().filter(r -> r.value("$.errors") != null
                    && "RATE_LIMITED".equals(r.errorCode())).count();
            assertThat(succeeded).as("exactly one call is admitted").isEqualTo(1);
            assertThat(limited).as("the other is RATE_LIMITED").isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }

        // Exactly one of the two relationships exists, and the refused one left no follow, request or notification.
        assertThat(count("SELECT count(*) FROM user_follow WHERE follower_id = ? AND followee_id IN (?, ?)", alice.id(),
                publicTarget.id(), privateTarget.id())
                + count("SELECT count(*) FROM follow_request WHERE requester_id = ?", alice.id())).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM notification WHERE actor_id = ? AND recipient_id IN (?, ?)", alice.id(),
                publicTarget.id(), privateTarget.id())).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM notification WHERE actor_id = ? AND type = 'NEW_FOLLOWER'", alice.id())
                + count("SELECT count(*) FROM notification WHERE actor_id = ? AND type = 'FOLLOW_REQUEST'", alice.id()))
                .as("one notification for the one admitted call, plus the first follow").isEqualTo(2);
        assertCountersMatchTheFollows();
    }

    @Test
    void aRefusedFollowOrRequestLeavesNoRowAndNoNotification_MINORR2() {
        settings.set(Settings.FOLLOW_MAX_PER_HOUR, 1, null);
        TestUser alice = createSignedInUser();
        TestUser publicTarget = createSignedInUser();
        TestUser privateTarget = privateUser();
        assertThat(follow(alice, createSignedInUser()).value("$.errors")).isNull();

        assertThat(follow(alice, publicTarget).errorCode()).isEqualTo("RATE_LIMITED");
        assertThat(follow(alice, privateTarget).errorCode()).isEqualTo("RATE_LIMITED");

        assertThat(follows(alice, publicTarget)).isFalse();
        assertThat(requested(alice, privateTarget)).isFalse();
        assertThat(count("SELECT count(*) FROM notification WHERE recipient_id IN (?, ?)", publicTarget.id(),
                privateTarget.id())).as("no NEW_FOLLOWER and no FOLLOW_REQUEST").isZero();
        assertCountersMatchTheFollows();
    }
    @Test
    void the_limit_is_read_from_the_runtime_setting_at_each_call_and_defaults_to_sixty_BR_2() {
        assertThat(settings.get(Settings.FOLLOW_MAX_PER_HOUR)).isEqualTo(60);
        TestUser alice = createSignedInUser();
        settings.set(Settings.FOLLOW_MAX_PER_HOUR, 1, null);
        assertThat(follow(alice, createSignedInUser()).value("$.errors")).isNull();
        assertThat(follow(alice, createSignedInUser()).errorCode()).isEqualTo("RATE_LIMITED");

        settings.set(Settings.FOLLOW_MAX_PER_HOUR, 2, null); // raised: takes effect at once, no restart
        assertThat(follow(alice, createSignedInUser()).value("$.errors")).isNull();
    }
}
