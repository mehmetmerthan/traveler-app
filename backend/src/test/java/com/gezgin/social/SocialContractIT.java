package com.gezgin.social;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.IntegrationTestBase;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The Phase 4 contract (API_CONTRACT section 10, "Social" and the sections after it): every new operation needs a token,
 * is mapped, and its document, which selects every field of its payload, is valid against the schema. Until P4-02 to
 * P4-05 implement them, a signed-in caller gets NOT_IMPLEMENTED (API_CONTRACT section 9, step 4). Each backend task
 * removes its operations from {@link #stubs()} when it implements them and tests them by behavior.
 */
class SocialContractIT extends IntegrationTestBase {

    private static final String ID = "3f2c1b9e-5d44-4c63-9f1a-0a1b2c3d4e5f";

    private static final String USER = """
            id username firstName lastName bio avatar { id url thumbnailUrl width height } cover { id url }
            isPrivate hometown { code name artworkKey } followersCount followingCount uniquePlacesCount checkInsCount
            earnedBadgesCount totalPoints socialLinks { platform url } viewerRelationship isContentHidden
            followsViewer hasRequestedViewer""";

    private static final String PAGE_INFO = "pageInfo { hasNextPage endCursor }";

    private static final String USER_CONNECTION = "{ edges { cursor node { " + USER + " } } " + PAGE_INFO + " }";

    private static final String PLACE = """
            id name category { code name iconKey } address locality adminArea provinceCode countryCode latitude longitude
            photo { url attribution } grantsBadge obtainableBadges { id code name group tier artworkKey rewardPoints }
            viewerVisitCount viewerFirstVisitAt viewerLastVisitAt""";

    private static final String CHECK_IN = "id author { " + USER + " } place { " + PLACE
            + " } caption photos { id url } createdAt editedAt viewerCanEdit viewerCanDelete likeCount commentCount"
            + " viewerHasLiked";

    private static final String CHECK_IN_CONNECTION = "{ edges { cursor node { " + CHECK_IN + " } } " + PAGE_INFO + " }";

    private static final String COMMENT = "id checkInId author { " + USER + " } body createdAt viewerCanDelete";

    private static final String EXPLORE_PLACE = "place { " + PLACE + " } distanceMeters recentCheckInCount";

    private static final String CITY = """
            code name provinceCode countryCode placesCount badge { id code name group tier artworkKey rewardPoints }
            placeGroups { group placesCount }
            landmarks: places(group: LANDMARKS, first: 5) { edges { cursor node { %s } } pageInfo { hasNextPage endCursor } }
            other: places(group: OTHER) { edges { node { id } } pageInfo { hasNextPage } }""".formatted(PLACE);

    private static final String NOTIFICATION = """
            id type target actor { %s } checkIn { %s } comment { %s }
            badge { id code name group tier artworkKey rewardPoints }
            challenge { id title current target status rewardPoints endsAt } month createdAt readAt isRead"""
            .formatted(USER, CHECK_IN, COMMENT);

    /** The follow, request, blocking, feed, like and comment operations (P4-02 and P4-03, implemented): documents that select every field of the answer. */
    static Stream<Arguments> socialOperations() {
        String follow = "{ user { " + USER + " } viewer { " + USER + " } }";
        String block = "{ userId isBlocked viewer { " + USER + " } }";
        return Stream.of(
                Arguments.of("followers", "{ followers(userId: \"%s\", first: 10, after: \"x\") %s }"
                        .formatted(ID, USER_CONNECTION)),
                Arguments.of("following", "{ following(userId: \"%s\") %s }".formatted(ID, USER_CONNECTION)),
                Arguments.of("incomingFollowRequests", """
                        { incomingFollowRequests(first: 5) { edges { cursor node { createdAt user { %s } } } %s } }"""
                        .formatted(USER, PAGE_INFO)),
                Arguments.of("incomingFollowRequestCount", "{ incomingFollowRequestCount }"),
                Arguments.of("blockedUsers", """
                        { blockedUsers { edges { cursor node { id username firstName lastName avatar { id url }
                          blockedAt } } %s } }""".formatted(PAGE_INFO)),
                Arguments.of("follow", "mutation { follow(input: { userId: \"%s\" }) %s }".formatted(ID, follow)),
                Arguments.of("unfollow", "mutation { unfollow(input: { userId: \"%s\" }) %s }".formatted(ID, follow)),
                Arguments.of("removeFollower",
                        "mutation { removeFollower(input: { userId: \"%s\" }) %s }".formatted(ID, follow)),
                Arguments.of("cancelFollowRequest",
                        "mutation { cancelFollowRequest(input: { userId: \"%s\" }) %s }".formatted(ID, follow)),
                Arguments.of("acceptFollowRequest",
                        "mutation { acceptFollowRequest(input: { userId: \"%s\" }) %s }".formatted(ID, follow)),
                Arguments.of("rejectFollowRequest",
                        "mutation { rejectFollowRequest(input: { userId: \"%s\" }) %s }".formatted(ID, follow)),
                Arguments.of("blockUser", "mutation { blockUser(input: { userId: \"%s\" }) %s }".formatted(ID, block)),
                Arguments.of("unblockUser",
                        "mutation { unblockUser(input: { userId: \"%s\" }) %s }".formatted(ID, block)),
                // feed, likes and comments (P4-03, implemented)
                Arguments.of("homeFeed", "{ homeFeed(first: 10, after: \"x\") %s }".formatted(CHECK_IN_CONNECTION)),
                Arguments.of("homeFeed with defaults", "{ homeFeed { %s } }".formatted(PAGE_INFO)),
                Arguments.of("checkInLikers",
                        "{ checkInLikers(checkInId: \"%s\", first: 10) %s }".formatted(ID, USER_CONNECTION)),
                Arguments.of("comments", """
                        { comments(checkInId: "%s", first: 10, after: "x") { edges { cursor node { %s } } %s } }"""
                        .formatted(ID, COMMENT, PAGE_INFO)),
                Arguments.of("commentRules", "{ commentRules { maxLength } }"),
                Arguments.of("likeCheckIn", "mutation { likeCheckIn(input: { checkInId: \"%s\" }) { checkIn { %s } } }"
                        .formatted(ID, CHECK_IN)),
                Arguments.of("unlikeCheckIn",
                        "mutation { unlikeCheckIn(input: { checkInId: \"%s\" }) { checkIn { %s } } }"
                                .formatted(ID, CHECK_IN)),
                Arguments.of("addComment", """
                        mutation { addComment(input: { checkInId: "%s", body: "Nice" }) { comment { %s } checkIn { %s } } }"""
                        .formatted(ID, COMMENT, CHECK_IN)),
                Arguments.of("deleteComment", """
                        mutation { deleteComment(input: { commentId: "%s" }) { success checkIn { %s } } }"""
                        .formatted(ID, CHECK_IN)));
    }

    @ParameterizedTest(name = "{0} requires a token")
    @MethodSource("socialOperations")
    void everySocialOperationRejectsAnonymousCallers(String name, String document) {
        GraphQlResponse response = graphql(document);

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    /** Every Phase 4 operation, with a document that selects every field of its answer. */
    static Stream<Arguments> stubs() {
        return Stream.of(
                // notifications and push: P4-04
                Arguments.of("notifications", """
                        { notifications(first: 10, after: "x") { edges { cursor node { %s } } %s } }"""
                        .formatted(NOTIFICATION, PAGE_INFO)),
                Arguments.of("notification", "{ notification(id: \"%s\") { %s } }".formatted(ID, NOTIFICATION)),
                Arguments.of("unreadNotificationCount", "{ unreadNotificationCount }"),
                Arguments.of("markNotificationRead", """
                        mutation { markNotificationRead(input: { notificationId: "%s" }) { notification { %s }
                          unreadCount } }""".formatted(ID, NOTIFICATION)),
                Arguments.of("markAllNotificationsRead", "mutation { markAllNotificationsRead { unreadCount } }"),
                Arguments.of("registerPushToken", """
                        mutation { registerPushToken(input: { token: "ExponentPushToken[abc]", platform: IOS })
                          { success } }"""),
                Arguments.of("unregisterPushToken",
                        "mutation { unregisterPushToken(input: { token: \"ExponentPushToken[abc]\" }) { success } }"),
                // search, explore, reports: P4-05
                Arguments.of("searchUsers", "{ searchUsers(text: \"ayse\", first: 10, after: \"x\") %s }"
                        .formatted(USER_CONNECTION)),
                Arguments.of("searchCities", """
                        { searchCities(text: "ank", first: 10, after: "x") { edges { cursor node { %s } } %s } }"""
                        .formatted(CITY, PAGE_INFO)),
                Arguments.of("exploreSections with a position", """
                        { exploreSections(position: { latitude: 39.9, longitude: 32.8 }) { kind hasMore
                          places { %s } } }""".formatted(EXPLORE_PLACE)),
                Arguments.of("exploreSections without a position", "{ exploreSections { kind hasMore places { distanceMeters } } }"),
                Arguments.of("exploreSection", """
                        { exploreSection(kind: BADGE_PLACES, position: { latitude: 39.9, longitude: 32.8 }, first: 10,
                          after: "x") { edges { cursor node { %s } } %s } }""".formatted(EXPLORE_PLACE, PAGE_INFO)),
                Arguments.of("city", "{ city(code: \"06\") { %s } }".formatted(CITY)),
                Arguments.of("reportContent", """
                        mutation { reportContent(input: { targetType: COMMENT, targetId: "%s", reason: SPAM,
                          note: "x" }) { reportId status alreadyReported } }""".formatted(ID)));
    }

    @ParameterizedTest(name = "{0} requires a token")
    @MethodSource("stubs")
    void everyOperationRejectsAnonymousCallers(String name, String document) {
        GraphQlResponse response = graphql(document);

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    @ParameterizedTest(name = "{0} is mapped and answers NOT_IMPLEMENTED")
    @MethodSource("stubs")
    void everyOperationIsMappedAndNotImplementedYet(String name, String document) {
        TestUser user = createSignedInUser();

        GraphQlResponse response = graphql(document, user.accessToken());

        // A schema or binding problem would answer VALIDATION_FAILED or INTERNAL_ERROR.
        assertThat(response.status()).isEqualTo(200);
        assertThat(response.errorCode()).isEqualTo("NOT_IMPLEMENTED");
    }

    @Test
    void everyReportTargetReasonAndPlatformIsInTheSchema() {
        TestUser user = createSignedInUser();

        for (String target : new String[] {"USER", "CHECKIN", "COMMENT", "PHOTO"}) {
            for (String reason : new String[] {"SPAM", "INAPPROPRIATE", "HARASSMENT", "FAKE", "OTHER"}) {
                String document = ("mutation { reportContent(input: { targetType: %s, targetId: \"%s\", reason: %s })"
                        + " { reportId } }").formatted(target, ID, reason);
                assertThat(graphql(document, user.accessToken()).errorCode()).isEqualTo("NOT_IMPLEMENTED");
            }
        }
        for (String platform : new String[] {"IOS", "ANDROID"}) {
            String document = ("mutation { registerPushToken(input: { token: \"ExpoPushToken[x]\", platform: %s })"
                    + " { success } }").formatted(platform);
            assertThat(graphql(document, user.accessToken()).errorCode()).isEqualTo("NOT_IMPLEMENTED");
        }
    }

    @Test
    void documentsThatBreakTheContractAreRejectedBeforeTheResolver() {
        TestUser user = createSignedInUser();

        // A mutation input and the required arguments are mandatory.
        assertThat(graphql("mutation { follow { user { id } } }", user.accessToken()).errorCode())
                .isEqualTo("VALIDATION_FAILED");
        assertThat(graphql("{ comments(first: 5) { pageInfo { hasNextPage } } }", user.accessToken()).errorCode())
                .isEqualTo("VALIDATION_FAILED");
        // A report reason outside the enum, and a blocked user is not a User: no profile content behind it.
        assertThat(graphql("mutation { reportContent(input: { targetType: USER, targetId: \"%s\", reason: BORING })"
                        .formatted(ID) + " { reportId } }", user.accessToken()).errorCode())
                .isEqualTo("VALIDATION_FAILED");
        assertThat(graphql("{ blockedUsers { edges { node { bio } } } }", user.accessToken()).errorCode())
                .isEqualTo("VALIDATION_FAILED");
    }
}
