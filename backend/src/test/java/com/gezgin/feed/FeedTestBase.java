package com.gezgin.feed;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.settings.Settings;
import com.gezgin.common.text.TextFolding;
import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.MediaTestBase;
import com.gezgin.testsupport.RecordingFeedEvents;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

/** Documents and fixtures shared by the feed, likes and comments integration tests. */
abstract class FeedTestBase extends MediaTestBase {

    static final String CHECK_IN = "id likeCount commentCount viewerHasLiked viewerCanDelete createdAt author { id }";
    static final String PAGE = "pageInfo { hasNextPage endCursor }";

    @Autowired
    protected RecordingFeedEvents events;

    @BeforeEach
    void relaxCheckInLimitsAndResetEvents() {
        events.reset();
        // The tests create many check-ins for one user at one place within moments.
        settings.set(Settings.CHECKIN_MAX_PER_HOUR, 1000, null);
        settings.set(Settings.CHECKIN_MAX_PER_DAY, 1000, null);
    }

    String token(TestUser user) {
        return freshToken(user);
    }

    // ---- state ------------------------------------------------------------------------------------

    TestUser privateUser() {
        TestUser user = createSignedInUser();
        makePrivate(user);
        return user;
    }

    void makePrivate(TestUser user) {
        jdbc.update("UPDATE user_profile SET is_private = true WHERE user_id = ?", user.id());
    }

    void suspend(TestUser user) {
        jdbc.update("UPDATE user_account SET suspended_at = now() WHERE id = ?", user.id());
    }

    /** An approved follow inserted directly (arranging a state, not testing follow). */
    void arrangeFollow(TestUser follower, TestUser followee) {
        jdbc.update("INSERT INTO user_follow (follower_id, followee_id, created_at) VALUES (?, ?, now())",
                follower.id(), followee.id());
        jdbc.update("UPDATE user_stats SET following_count = following_count + 1 WHERE user_id = ?", follower.id());
        jdbc.update("UPDATE user_stats SET follower_count = follower_count + 1 WHERE user_id = ?", followee.id());
    }

    void arrangeBlock(TestUser blocker, TestUser blocked) {
        jdbc.update("INSERT INTO user_block (blocker_id, blocked_id, created_at) VALUES (?, ?, now())",
                blocker.id(), blocked.id());
    }

    int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    // ---- places and check-ins ---------------------------------------------------------------------

    UUID place() {
        UUID id = UUID.randomUUID();
        String name = "Place " + id;
        OffsetDateTime now = OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        jdbc.update("""
                INSERT INTO place (id, provider, external_id, name, name_normalized, search_text, category_code, latitude,
                                   longitude, admin_area, province_code, country_code, checkin_radius_m, last_synced_at,
                                   created_at)
                VALUES (?, 'GOOGLE', ?, ?, ?, ?, 'OTHER', 41.0, 29.0, 'Istanbul', '34', 'TR', NULL, ?, ?)""",
                id, "ref-" + id, name, TextFolding.fold(name), TextFolding.fold(name), now, now);
        return id;
    }

    /** A check-in through the real operation; the clock moves a second first, so created times differ and ascend. */
    UUID checkIn(TestUser user) {
        return checkIn(user, place());
    }

    UUID checkIn(TestUser user, UUID placeId) {
        clock.advance(Duration.ofSeconds(1));
        Map<String, Object> position = Map.of("latitude", 41.0, "longitude", 29.0, "accuracyMeters", 10.0,
                "isMocked", false);
        Map<String, Object> input = new HashMap<>();
        input.put("clientRequestId", UUID.randomUUID().toString());
        input.put("placeId", placeId.toString());
        input.put("position", position);
        GraphQlResponse response = graphql("""
                mutation($input: CreateCheckInInput!) { createCheckIn(input: $input) { checkIn { id } } }""",
                Map.of("input", input), token(user));
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        return UUID.fromString(response.path("$.data.createCheckIn.checkIn.id"));
    }

    void deleteCheckIn(TestUser owner, UUID checkInId) {
        GraphQlResponse response = graphql("mutation { deleteCheckIn(input: { checkInId: \"%s\" }) { success } }"
                .formatted(checkInId), token(owner));
        assertThat(response.value("$.errors")).as(response.body()).isNull();
    }

    // ---- operations ---------------------------------------------------------------------------------

    GraphQlResponse like(TestUser viewer, UUID checkInId) {
        return graphql("mutation { likeCheckIn(input: { checkInId: \"%s\" }) { checkIn { %s } } }"
                .formatted(checkInId, CHECK_IN), token(viewer));
    }

    GraphQlResponse unlike(TestUser viewer, UUID checkInId) {
        return graphql("mutation { unlikeCheckIn(input: { checkInId: \"%s\" }) { checkIn { %s } } }"
                .formatted(checkInId, CHECK_IN), token(viewer));
    }

    GraphQlResponse likers(TestUser viewer, UUID checkInId, Integer first, String after) {
        return graphql("{ checkInLikers(checkInId: \"%s\"%s%s) { edges { cursor node { id } } %s } }".formatted(checkInId,
                first == null ? "" : ", first: " + first, after == null ? "" : ", after: \"" + after + "\"", PAGE),
                token(viewer));
    }

    GraphQlResponse comment(TestUser viewer, UUID checkInId, String body) {
        return graphql("""
                mutation($input: AddCommentInput!) { addComment(input: $input) {
                  comment { id checkInId body createdAt viewerCanDelete author { id } } checkIn { %s } } }"""
                .formatted(CHECK_IN), Map.of("input", Map.of("checkInId", checkInId.toString(), "body", body)),
                token(viewer));
    }

    GraphQlResponse deleteComment(TestUser viewer, String commentId) {
        return graphql("mutation { deleteComment(input: { commentId: \"%s\" }) { success checkIn { %s } } }"
                .formatted(commentId, CHECK_IN), token(viewer));
    }

    GraphQlResponse comments(TestUser viewer, UUID checkInId, Integer first, String after) {
        return graphql("""
                { comments(checkInId: "%s"%s%s) { edges { cursor node { id body viewerCanDelete author { id } } } %s } }"""
                .formatted(checkInId, first == null ? "" : ", first: " + first,
                        after == null ? "" : ", after: \"" + after + "\"", PAGE), token(viewer));
    }

    GraphQlResponse feed(TestUser viewer, Integer first, String after) {
        List<String> arguments = new ArrayList<>();
        if (first != null) {
            arguments.add("first: " + first);
        }
        if (after != null) {
            arguments.add("after: \"" + after + "\"");
        }
        String list = arguments.isEmpty() ? "" : "(" + String.join(", ", arguments) + ")";
        return graphql("{ homeFeed%s { edges { cursor node { %s } } %s } }".formatted(list, CHECK_IN, PAGE),
                token(viewer));
    }

    /** The ids of the nodes of a connection answer, in order. */
    static List<String> ids(GraphQlResponse response, String root) {
        return response.path("$.data." + root + ".edges[*].node.id");
    }

    static List<String> strings(UUID... ids) {
        List<String> result = new ArrayList<>();
        for (UUID id : ids) {
            result.add(id.toString());
        }
        return result;
    }

    // ---- counters equal a recount (BR-14.1, BR-14.5, BR-22) ----------------------------------------------

    void assertCountersMatchRows() {
        List<Map<String, Object>> wrong = jdbc.queryForList("""
                SELECT c.id, c.like_count, c.comment_count FROM checkin c
                WHERE c.like_count <> (SELECT count(*) FROM checkin_like l WHERE l.checkin_id = c.id)
                   OR c.comment_count <> (SELECT count(*) FROM comment m WHERE m.checkin_id = c.id AND m.deleted_at IS NULL)""");
        assertThat(wrong).as("check-ins whose counters differ from their like and live comment rows").isEmpty();
    }

    // ---- concurrency --------------------------------------------------------------------------------

    /** Runs the tasks at the same moment on separate threads and returns their answers. */
    <T> List<T> together(List<Callable<T>> tasks) throws Exception {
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

    void assertNoServerErrors(List<GraphQlResponse> responses) {
        for (GraphQlResponse response : responses) {
            assertThat(response.errorCodeOrNull()).as(response.body()).isNotIn("INTERNAL_ERROR");
        }
    }
}
