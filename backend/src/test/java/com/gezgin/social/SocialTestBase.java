package com.gezgin.social;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.text.TextFolding;
import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.MediaTestBase;
import com.gezgin.testsupport.RecordingSocialEvents;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

/** Documents and fixtures shared by the social integration tests (follow, privacy, blocking). */
abstract class SocialTestBase extends MediaTestBase {

    static final String USER_FIELDS = """
            id username firstName lastName bio avatar { id url } cover { id url } isPrivate followersCount followingCount
            checkInsCount viewerRelationship isContentHidden followsViewer hasRequestedViewer""";

    @Autowired
    protected RecordingSocialEvents events;

    @BeforeEach
    void resetSocialEvents() {
        events.reset();
    }

    // ---- accounts and state ------------------------------------------------------------------

    String token(TestUser user) {
        return freshToken(user);
    }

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

    /** Inserts an approved follow directly, keeping the counters right (for arranging a state, not for testing follow). */
    void arrangeFollow(TestUser follower, TestUser followee) {
        jdbc.update("INSERT INTO user_follow (follower_id, followee_id, created_at) VALUES (?, ?, now())",
                follower.id(), followee.id());
        jdbc.update("UPDATE user_stats SET following_count = following_count + 1 WHERE user_id = ?", follower.id());
        jdbc.update("UPDATE user_stats SET follower_count = follower_count + 1 WHERE user_id = ?", followee.id());
    }

    void arrangeRequest(TestUser requester, TestUser target) {
        jdbc.update("INSERT INTO follow_request (requester_id, target_id, created_at) VALUES (?, ?, now())",
                requester.id(), target.id());
    }

    void arrangeBlock(TestUser blocker, TestUser blocked) {
        jdbc.update("INSERT INTO user_block (blocker_id, blocked_id, created_at) VALUES (?, ?, now())",
                blocker.id(), blocked.id());
    }

    int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    boolean follows(TestUser follower, TestUser followee) {
        return count("SELECT count(*) FROM user_follow WHERE follower_id = ? AND followee_id = ?",
                follower.id(), followee.id()) == 1;
    }

    boolean requested(TestUser requester, TestUser target) {
        return count("SELECT count(*) FROM follow_request WHERE requester_id = ? AND target_id = ?",
                requester.id(), target.id()) == 1;
    }

    boolean blocked(TestUser blocker, TestUser blockedUser) {
        return count("SELECT count(*) FROM user_block WHERE blocker_id = ? AND blocked_id = ?",
                blocker.id(), blockedUser.id()) == 1;
    }

    /** The stored follower counter. */
    int followers(TestUser user) {
        return count("SELECT follower_count FROM user_stats WHERE user_id = ?", user.id());
    }

    /** The stored following counter. */
    int following(TestUser user) {
        return count("SELECT following_count FROM user_stats WHERE user_id = ?", user.id());
    }

    /** Both counters of every user must equal the recount of the follow rows (BR-12.5). */
    void assertCountersMatchTheFollows() {
        List<Map<String, Object>> wrong = jdbc.queryForList("""
                SELECT s.user_id, s.follower_count, s.following_count
                FROM user_stats s
                WHERE s.follower_count <> (SELECT count(*) FROM user_follow f WHERE f.followee_id = s.user_id)
                   OR s.following_count <> (SELECT count(*) FROM user_follow f WHERE f.follower_id = s.user_id)""");
        assertThat(wrong).as("users whose follow counters differ from the follow rows").isEmpty();
    }

    // ---- places, check-ins, photos ------------------------------------------------------------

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

    /** A check-in with one photo: its id and the URL of the photo. */
    record Posted(UUID checkInId, String photoUrl) {}

    Posted checkInWithPhoto(TestUser user, UUID placeId) {
        UUID mediaId = idOf(uploadJpeg(token(user)));
        Map<String, Object> position = new HashMap<>();
        position.put("latitude", 41.0);
        position.put("longitude", 29.0);
        position.put("accuracyMeters", 10.0);
        position.put("isMocked", false);
        Map<String, Object> input = new HashMap<>();
        input.put("clientRequestId", UUID.randomUUID().toString());
        input.put("placeId", placeId.toString());
        input.put("position", position);
        input.put("mediaIds", List.of(mediaId.toString()));
        GraphQlResponse response = graphql("""
                mutation($input: CreateCheckInInput!) { createCheckIn(input: $input) { checkIn { id photos { url } } } }""",
                Map.of("input", input), token(user));
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        return new Posted(UUID.fromString(response.path("$.data.createCheckIn.checkIn.id")),
                response.path("$.data.createCheckIn.checkIn.photos[0].url"));
    }

    /** An avatar uploaded and set through the real operations; returns its URL. */
    String setAvatar(TestUser user) {
        UUID mediaId = idOf(uploadJpeg(token(user)));
        GraphQlResponse response = graphql("""
                mutation($input: UpdateProfileInput!) { updateProfile(input: $input) { user { avatar { url } } } }""",
                Map.of("input", Map.of("avatarMediaId", mediaId.toString())), token(user));
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        return response.path("$.data.updateProfile.user.avatar.url");
    }

    // ---- operations ---------------------------------------------------------------------------

    GraphQlResponse op(String operation, TestUser caller, TestUser other) {
        return graphql("mutation($input: %s) { %s(input: $input) { user { %s } viewer { %s } } }".formatted(
                inputType(operation), operation, USER_FIELDS, USER_FIELDS),
                Map.of("input", Map.of("userId", other.id().toString())), token(caller));
    }

    GraphQlResponse follow(TestUser caller, TestUser other) {
        return op("follow", caller, other);
    }

    GraphQlResponse unfollow(TestUser caller, TestUser other) {
        return op("unfollow", caller, other);
    }

    GraphQlResponse removeFollower(TestUser caller, TestUser other) {
        return op("removeFollower", caller, other);
    }

    GraphQlResponse cancel(TestUser caller, TestUser other) {
        return op("cancelFollowRequest", caller, other);
    }

    GraphQlResponse accept(TestUser caller, TestUser other) {
        return op("acceptFollowRequest", caller, other);
    }

    GraphQlResponse reject(TestUser caller, TestUser other) {
        return op("rejectFollowRequest", caller, other);
    }

    GraphQlResponse block(TestUser caller, TestUser other) {
        return blockOp("blockUser", caller, other);
    }

    GraphQlResponse unblock(TestUser caller, TestUser other) {
        return blockOp("unblockUser", caller, other);
    }

    private GraphQlResponse blockOp(String operation, TestUser caller, TestUser other) {
        return graphql("mutation($input: %s) { %s(input: $input) { userId isBlocked viewer { %s } } }".formatted(
                inputType(operation), operation, USER_FIELDS),
                Map.of("input", Map.of("userId", other.id().toString())), token(caller));
    }

    private static String inputType(String operation) {
        return Character.toUpperCase(operation.charAt(0)) + operation.substring(1) + "Input!";
    }

    GraphQlResponse setPrivacy(TestUser user, boolean isPrivate) {
        return graphql("""
                mutation($input: SetProfilePrivacyInput!) { setProfilePrivacy(input: $input) { user { isPrivate } } }""",
                Map.of("input", Map.of("isPrivate", isPrivate)), token(user));
    }

    GraphQlResponse user(TestUser viewer, TestUser target) {
        return graphql("query($id: ID!) { user(id: $id) { " + USER_FIELDS + " } }",
                Map.of("id", target.id().toString()), token(viewer));
    }

    /** The relationship the viewer sees on the target's profile. */
    String relationship(TestUser viewer, TestUser target) {
        GraphQlResponse response = user(viewer, target);
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        return response.path("$.data.user.viewerRelationship");
    }

    /** The user ids of a connection answer, in order. */
    static List<String> userIds(GraphQlResponse response, String field) {
        return response.path("$.data." + field + ".edges[*].node.id");
    }

    GraphQlResponse people(String field, TestUser viewer, TestUser target, Integer first, String after) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("id", target.id().toString());
        variables.put("first", first);
        variables.put("after", after);
        return graphql("""
                query($id: ID!, $first: Int, $after: String) { %s(userId: $id, first: $first, after: $after) {
                  edges { cursor node { %s } } pageInfo { hasNextPage endCursor } } }""".formatted(field, USER_FIELDS),
                variables, token(viewer));
    }
}
