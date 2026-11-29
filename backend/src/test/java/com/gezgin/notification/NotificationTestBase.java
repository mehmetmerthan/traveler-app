package com.gezgin.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.settings.Settings;
import com.gezgin.common.text.TextFolding;
import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.MediaTestBase;
import com.gezgin.testsupport.RecordingPushSender;
import com.gezgin.testsupport.TrackingPushExecutor;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

/** Documents and fixtures shared by the notification and push integration tests. */
abstract class NotificationTestBase extends MediaTestBase {

    static final String NODE = "id type target actor { id username } checkIn { id } comment { id body } month createdAt"
            + " readAt isRead";
    static final String PAGE = "pageInfo { hasNextPage endCursor }";
    static final String TOKEN = "ExponentPushToken[abcdefghijklmnopqrstuv]";

    @Autowired
    protected RecordingPushSender pushes;

    @Autowired
    protected TrackingPushExecutor pushExecutor;

    @BeforeEach
    void resetPushAndLimits() {
        // These suites are about notifications of social events; badges (and their notifications) have their own (BadgesIT).
        jdbc.update("UPDATE badge SET active = FALSE");
        pushes.reset();
        settings.set(Settings.CHECKIN_MAX_PER_HOUR, 1000, null);
        settings.set(Settings.CHECKIN_MAX_PER_DAY, 1000, null);
    }

    String token(TestUser user) {
        return freshToken(user);
    }

    int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    // ---- state ------------------------------------------------------------------------------

    void makePrivate(TestUser user) {
        jdbc.update("UPDATE user_profile SET is_private = true WHERE user_id = ?", user.id());
    }

    void setLanguage(TestUser user, String language) {
        jdbc.update("UPDATE user_profile SET language = ? WHERE user_id = ?", language, user.id());
    }

    void suspend(TestUser user) {
        jdbc.update("UPDATE user_account SET suspended_at = now() WHERE id = ?", user.id());
    }

    void arrangeBlock(TestUser blocker, TestUser blocked) {
        jdbc.update("INSERT INTO user_block (blocker_id, blocked_id, created_at) VALUES (?, ?, now())",
                blocker.id(), blocked.id());
    }

    void arrangeToken(TestUser user, String token) {
        jdbc.update("""
                INSERT INTO push_token (token, user_id, platform, session_family_id, created_at, updated_at)
                VALUES (?, ?, 'IOS', ?, now(), now())""", token, user.id(), user.sessionId());
    }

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

    UUID checkIn(TestUser user) {
        clock.advance(Duration.ofSeconds(1));
        Map<String, Object> input = new HashMap<>();
        input.put("clientRequestId", UUID.randomUUID().toString());
        input.put("placeId", place().toString());
        input.put("position", Map.of("latitude", 41.0, "longitude", 29.0, "accuracyMeters", 10.0, "isMocked", false));
        GraphQlResponse response = graphql("""
                mutation($input: CreateCheckInInput!) { createCheckIn(input: $input) { checkIn { id } } }""",
                Map.of("input", input), token(user));
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        return UUID.fromString(response.path("$.data.createCheckIn.checkIn.id"));
    }

    // ---- operations -------------------------------------------------------------------------

    /** Waits for the pushes started by the operation just answered, then returns its answer. */
    private GraphQlResponse settled(GraphQlResponse response) {
        pushExecutor.awaitIdle();
        return response;
    }

    GraphQlResponse follow(TestUser caller, TestUser other) {
        return settled(graphql("mutation { follow(input: { userId: \"%s\" }) { user { id } } }".formatted(other.id()), token(caller)));
    }

    GraphQlResponse unfollow(TestUser caller, TestUser other) {
        return settled(graphql("mutation { unfollow(input: { userId: \"%s\" }) { user { id } } }".formatted(other.id()), token(caller)));
    }

    GraphQlResponse accept(TestUser caller, TestUser requester) {
        return settled(graphql("mutation { acceptFollowRequest(input: { userId: \"%s\" }) { user { id } } }"
                .formatted(requester.id()), token(caller)));
    }

    GraphQlResponse like(TestUser viewer, UUID checkInId) {
        return settled(graphql("mutation { likeCheckIn(input: { checkInId: \"%s\" }) { checkIn { id } } }".formatted(checkInId),
                token(viewer)));
    }

    GraphQlResponse unlike(TestUser viewer, UUID checkInId) {
        return settled(graphql("mutation { unlikeCheckIn(input: { checkInId: \"%s\" }) { checkIn { id } } }".formatted(checkInId),
                token(viewer)));
    }

    GraphQlResponse comment(TestUser viewer, UUID checkInId, String body) {
        return settled(graphql("""
                mutation($input: AddCommentInput!) { addComment(input: $input) { comment { id } } }""",
                Map.of("input", Map.of("checkInId", checkInId.toString(), "body", body)), token(viewer)));
    }

    GraphQlResponse deleteComment(TestUser viewer, String commentId) {
        return graphql("mutation { deleteComment(input: { commentId: \"%s\" }) { success } }".formatted(commentId),
                token(viewer));
    }

    void deleteCheckIn(TestUser owner, UUID checkInId) {
        GraphQlResponse response = graphql("mutation { deleteCheckIn(input: { checkInId: \"%s\" }) { success } }"
                .formatted(checkInId), token(owner));
        assertThat(response.value("$.errors")).as(response.body()).isNull();
    }

    GraphQlResponse list(TestUser viewer, Integer first, String after) {
        String arguments = (first == null ? "" : "first: " + first) + (after == null ? "" : ", after: \"" + after + "\"");
        String list = arguments.isBlank() ? "" : "(" + arguments.replaceFirst("^, ", "") + ")";
        return graphql("{ notifications%s { edges { cursor node { %s } } %s } }".formatted(list, NODE, PAGE), token(viewer));
    }

    GraphQlResponse one(TestUser viewer, String id) {
        return graphql("{ notification(id: \"%s\") { %s } }".formatted(id, NODE), token(viewer));
    }

    int unread(TestUser viewer) {
        GraphQlResponse response = graphql("{ unreadNotificationCount }", token(viewer));
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        return response.path("$.data.unreadNotificationCount");
    }

    GraphQlResponse markRead(TestUser viewer, String id) {
        return graphql("""
                mutation { markNotificationRead(input: { notificationId: "%s" }) { unreadCount notification { %s } } }"""
                .formatted(id, NODE), token(viewer));
    }

    GraphQlResponse markAll(TestUser viewer) {
        return graphql("mutation { markAllNotificationsRead { unreadCount } }", token(viewer));
    }

    GraphQlResponse register(TestUser viewer, String token) {
        return graphql("""
                mutation { registerPushToken(input: { token: "%s", platform: IOS }) { success } }""".formatted(token),
                token(viewer));
    }

    GraphQlResponse unregister(TestUser viewer, String token) {
        return graphql("mutation { unregisterPushToken(input: { token: \"%s\" }) { success } }".formatted(token),
                token(viewer));
    }

    /** The ids of the listed notifications, newest first. */
    List<String> listedIds(TestUser viewer) {
        GraphQlResponse response = list(viewer, 50, null);
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        return response.path("$.data.notifications.edges[*].node.id");
    }

    List<String> listedTypes(TestUser viewer) {
        GraphQlResponse response = list(viewer, 50, null);
        return response.path("$.data.notifications.edges[*].node.type");
    }
}
