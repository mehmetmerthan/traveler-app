package com.gezgin.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** ADM-1, BR-12.10, BR-20.3, D-047: the user list, search and filters, suspension and its lifting. */
class AdminUsersIT extends AdminTestBase {

    static final String USERS = """
            query($search: String, $suspended: Boolean, $unverified: Boolean, $first: Int, $after: String) {
              adminUsers(search: $search, suspended: $suspended, unverified: $unverified, first: $first, after: $after) {
                edges { cursor node { id username email firstName lastName role verified suspended suspendedAt createdAt
                                      checkInsCount followersCount followingCount badgesCount totalPoints } }
                pageInfo { hasNextPage endCursor } } }""";
    static final String SUSPEND = "mutation($id: ID!) { adminSuspendUser(input: {userId: $id}) { id suspended suspendedAt } }";
    static final String UNSUSPEND = "mutation($id: ID!) { adminUnsuspendUser(input: {userId: $id}) { id suspended suspendedAt } }";

    private static Map<String, Object> vars(Object... pairs) {
        Map<String, Object> map = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], pairs[i + 1]);
        }
        return map;
    }

    private List<String> usernames(GraphQlResponse response) {
        return response.path("$.data.adminUsers.edges[*].node.username");
    }

    private TestUser named(String username, String email, String first, String last) {
        TestUser user = createSignedInUser();
        jdbc.update("UPDATE user_account SET username = ?, email = ? WHERE id = ?", username, email, user.id());
        jdbc.update("UPDATE user_profile SET first_name = ?, last_name = ? WHERE user_id = ?", first, last, user.id());
        return user;
    }

    // ---- the list ---------------------------------------------------------------------------------

    @Test
    void theListShowsRoleStateAndCountersAndPagesNewestFirst_ADM1() {
        TestUser one = createSignedInUser();
        TestUser two = createSignedInUser();
        jdbc.update("UPDATE user_account SET created_at = created_at + interval '1 hour' WHERE id = ?", two.id());
        jdbc.update("UPDATE user_stats SET checkin_count = 4, follower_count = 3, following_count = 2, badge_count = 1,"
                + " total_points = 77 WHERE user_id = ?", two.id());

        GraphQlResponse page = adminOk(USERS, vars("first", 2));
        assertThat(page.<List<String>>path("$.data.adminUsers.edges[*].node.id")).startsWith(two.id().toString());
        assertThat((Boolean) page.path("$.data.adminUsers.pageInfo.hasNextPage")).isTrue();
        Map<String, Object> row = page.path("$.data.adminUsers.edges[0].node");
        assertThat(row).containsEntry("role", "USER").containsEntry("verified", true).containsEntry("suspended", false)
                .containsEntry("checkInsCount", 4).containsEntry("followersCount", 3).containsEntry("followingCount", 2)
                .containsEntry("badgesCount", 1).containsEntry("totalPoints", 77);
        assertThat(page.<String>path("$.data.adminUsers.edges[1].node.role")).isIn("USER", "ADMIN");

        GraphQlResponse next = adminOk(USERS, vars("first", 2, "after", page.path("$.data.adminUsers.pageInfo.endCursor")));
        assertThat(next.<List<String>>path("$.data.adminUsers.edges[*].node.id"))
                .doesNotContainAnyElementsOf(page.<List<String>>path("$.data.adminUsers.edges[*].node.id"));
        assertThat((Boolean) next.path("$.data.adminUsers.pageInfo.hasNextPage")).isFalse();
        assertThat(one).isNotNull();
        assertThat(admin(USERS, vars("first", 0)).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(admin(USERS, vars("first", 51)).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(admin(USERS, vars("after", "garbage")).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(audit("USER_SUSPEND")).as("reads are not audited").isZero();
        assertThat(count("SELECT count(*) FROM admin_audit_log")).isZero();
    }

    @Test
    void searchFoldsTurkishLettersAndMatchesUsernameEmailAndNames_ADM1() {
        named("ismail_k", "ismail.k@example.com", "İsmail", "Çelik");
        named("zeynep", "z.demir@example.org", "Zeynep", "Demir");
        named("other_one", "other@example.net", "Other", "Person");

        assertThat(usernames(adminOk(USERS, vars("search", "ISMAIL")))).containsExactly("ismail_k");
        assertThat(usernames(adminOk(USERS, vars("search", "ısmail")))).containsExactly("ismail_k");
        assertThat(usernames(adminOk(USERS, vars("search", "celik")))).containsExactly("ismail_k");
        assertThat(usernames(adminOk(USERS, vars("search", "ÇELIK")))).containsExactly("ismail_k");
        assertThat(usernames(adminOk(USERS, vars("search", "zeynep demir")))).containsExactly("zeynep");
        assertThat(usernames(adminOk(USERS, vars("search", "example.org")))).containsExactly("zeynep");
        assertThat(usernames(adminOk(USERS, vars("search", "other_"))))
                .as("the underscore is a literal, not a wildcard").containsExactly("other_one");
        assertThat(usernames(adminOk(USERS, vars("search", "100%")))).isEmpty();
        assertThat(usernames(adminOk(USERS, vars("search", "   ")))).hasSizeGreaterThanOrEqualTo(4);
    }

    @Test
    void theSuspendedAndUnverifiedFiltersSelectWhatTheySay_ADM1() {
        TestUser suspended = named("filter_suspended", "fs@example.com", "A", "B");
        TestUser unverified = named("filter_unverified", "fu@example.com", "A", "B");
        TestUser plain = named("filter_plain", "fp@example.com", "A", "B");
        jdbc.update("UPDATE user_account SET suspended_at = now() WHERE id = ?", suspended.id());
        jdbc.update("UPDATE user_account SET email_verified_at = NULL WHERE id = ?", unverified.id());

        assertThat(usernames(adminOk(USERS, vars("search", "filter_", "suspended", true)))).containsExactly("filter_suspended");
        assertThat(usernames(adminOk(USERS, vars("search", "filter_", "unverified", true)))).containsExactly("filter_unverified");
        assertThat(usernames(adminOk(USERS, vars("search", "filter_", "suspended", false, "unverified", false))))
                .containsExactly("filter_plain");
        GraphQlResponse row = adminOk(USERS, vars("search", "filter_suspended"));
        assertThat((Boolean) row.path("$.data.adminUsers.edges[0].node.suspended")).isTrue();
        assertThat(row.<String>path("$.data.adminUsers.edges[0].node.suspendedAt")).isNotNull();
        assertThat(plain).isNotNull();
    }

    // ---- suspension -------------------------------------------------------------------------------

    @Test
    void suspendingRevokesSessionsAndPushTokensBlocksSignInAndHidesTheUserEverywhereUntilUnsuspended_BR12_10() {
        Real target = real("suspend_me");
        TestUser viewer = createSignedInUser();
        UUID place = place();
        UUID checkIn = checkInOk(target.user(), place);
        assertThat(graphql("mutation($i: RegisterPushTokenInput!) { registerPushToken(input: $i) { success } }",
                Map.of("i", Map.of("token", "ExponentPushToken[abc123]", "platform", "IOS")), token(target.user())).value("$.errors"))
                .isNull();
        // The viewer follows the target (arranged: a follow is not what is tested here).
        jdbc.update("INSERT INTO user_follow (follower_id, followee_id, created_at) VALUES (?, ?, now())", viewer.id(), target.user().id());
        jdbc.update("UPDATE user_stats SET following_count = 1 WHERE user_id = ?", viewer.id());
        jdbc.update("UPDATE user_stats SET follower_count = 1 WHERE user_id = ?", target.user().id());
        assertVisible(viewer, target, checkIn, true);
        assertThat(count("SELECT count(*) FROM push_token WHERE user_id = ?", target.user().id())).isEqualTo(1);

        GraphQlResponse suspended = adminOk(SUSPEND, vars("id", target.user().id().toString()));
        assertThat((Boolean) suspended.path("$.data.adminSuspendUser.suspended")).isTrue();
        assertThat(audit("USER_SUSPEND")).isEqualTo(1);

        // Sessions and push tokens are gone in the same transaction.
        assertThat(count("SELECT count(*) FROM user_session WHERE user_id = ? AND revoked_at IS NULL", target.user().id())).isZero();
        assertThat(count("SELECT count(*) FROM push_token WHERE user_id = ?", target.user().id())).isZero();
        // The token and the refresh token fail at once (D-047), and sign-in is refused with the reason.
        assertThat(graphql("{ me { id } }", target.user().accessToken()).errorCode()).isEqualTo("UNAUTHENTICATED");
        assertThat(graphql("mutation($i: RefreshSessionInput!) { refreshSession(input: $i) { accessToken } }",
                Map.of("i", Map.of("refreshToken", target.refreshToken()))).errorCode()).isEqualTo("UNAUTHENTICATED");
        GraphQlResponse login = graphql("mutation($i: LoginInput!) { login(input: $i) { accessToken } }",
                Map.of("i", Map.of("login", target.username(), "password", "Passw0rd!x", "device", Map.of("platform", "IOS"))));
        assertThat(login.errorCode()).isEqualTo("ACCOUNT_SUSPENDED");
        // Invisible through every path of the one policy; the follow itself is untouched.
        assertVisible(viewer, target, checkIn, false);
        assertThat(count("SELECT count(*) FROM user_follow WHERE follower_id = ? AND followee_id = ?", viewer.id(),
                target.user().id())).isEqualTo(1);
        // A second suspension changes nothing and is still a success and an audited action.
        assertThat((Boolean) adminOk(SUSPEND, vars("id", target.user().id().toString())).path("$.data.adminSuspendUser.suspended")).isTrue();
        assertThat(audit("USER_SUSPEND")).isEqualTo(2);

        GraphQlResponse lifted = adminOk(UNSUSPEND, vars("id", target.user().id().toString()));
        assertThat((Boolean) lifted.path("$.data.adminUnsuspendUser.suspended")).isFalse();
        assertThat(lifted.<String>path("$.data.adminUnsuspendUser.suspendedAt")).isNull();
        assertThat(audit("USER_UNSUSPEND")).isEqualTo(1);
        // Sessions stay revoked: the user signs in again, and is visible again with the follow intact.
        assertThat(graphql("{ me { id } }", target.user().accessToken()).errorCode()).isEqualTo("UNAUTHENTICATED");
        GraphQlResponse again = graphql("mutation($i: LoginInput!) { login(input: $i) { accessToken } }",
                Map.of("i", Map.of("login", target.username(), "password", "Passw0rd!x", "device", Map.of("platform", "IOS"))));
        assertThat(again.value("$.errors")).as(again.body()).isNull();
        assertVisible(viewer, target, checkIn, true);
    }

    /** The target in the profile, the search, the feed, the check-in and the leaderboards, as the viewer sees them. */
    private void assertVisible(TestUser viewer, Real target, UUID checkIn, boolean visible) {
        String token = token(viewer);
        GraphQlResponse profile = graphql("query($id: ID) { user(id: $id) { id username } }",
                Map.of("id", target.user().id().toString()), token);
        GraphQlResponse search = graphql("query($t: String!) { searchUsers(text: $t) { edges { node { username } } } }",
                Map.of("t", target.username()), token);
        GraphQlResponse feed = graphql("{ homeFeed { edges { node { id } } } }", token);
        GraphQlResponse one = graphql("query($id: ID!) { checkIn(id: $id) { id } }", Map.of("id", checkIn.toString()), token);
        GraphQlResponse allTime = graphql("{ leaderboard(audience: GLOBAL, period: ALL_TIME) { edges { node { user { username } } } } }", token);
        GraphQlResponse month = graphql("{ leaderboard(audience: GLOBAL, period: THIS_MONTH) { edges { node { user { username } } } } }", token);
        if (visible) {
            assertThat(profile.value("$.errors")).as(profile.body()).isNull();
            assertThat(search.<List<String>>path("$.data.searchUsers.edges[*].node.username")).contains(target.username());
            assertThat(feed.<List<String>>path("$.data.homeFeed.edges[*].node.id")).contains(checkIn.toString());
            assertThat(one.value("$.errors")).as(one.body()).isNull();
            assertThat(allTime.<List<String>>path("$.data.leaderboard.edges[*].node.user.username")).contains(target.username());
            assertThat(month.<List<String>>path("$.data.leaderboard.edges[*].node.user.username")).contains(target.username());
        } else {
            assertThat(profile.errorCode()).isEqualTo("NOT_FOUND");
            assertThat(search.<List<String>>path("$.data.searchUsers.edges[*].node.username")).doesNotContain(target.username());
            assertThat(feed.<List<String>>path("$.data.homeFeed.edges[*].node.id")).doesNotContain(checkIn.toString());
            assertThat(one.errorCode()).isEqualTo("NOT_FOUND");
            assertThat(allTime.<List<String>>path("$.data.leaderboard.edges[*].node.user.username")).doesNotContain(target.username());
            assertThat(month.<List<String>>path("$.data.leaderboard.edges[*].node.user.username")).doesNotContain(target.username());
        }
    }

    @Test
    void anAdministratorAccountCannotBeSuspendedNotEvenByItself_BR20_3() {
        TestUser other = createSignedInUser("ADMIN");
        GraphQlResponse refused = admin(SUSPEND, vars("id", other.id().toString()));
        assertThat(violations(refused)).containsExactly("userId/AdminAccount");
        assertThat(violations(admin(SUSPEND, vars("id", admin.id().toString())))).containsExactly("userId/AdminAccount");
        assertThat(violations(admin(UNSUSPEND, vars("id", admin.id().toString())))).containsExactly("userId/AdminAccount");
        assertThat(count("SELECT count(*) FROM user_account WHERE suspended_at IS NOT NULL")).isZero();
        assertThat(count("SELECT count(*) FROM admin_audit_log")).isZero();
    }

    @Test
    void anUnknownOrMalformedUserIsRejected_BR20_3() {
        assertThat(admin(SUSPEND, vars("id", UUID.randomUUID().toString())).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(admin(SUSPEND, vars("id", "nope")).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(admin(UNSUSPEND, vars("id", UUID.randomUUID().toString())).errorCode()).isEqualTo("NOT_FOUND");
    }

    @Test
    void suspensionNeverTouchesTheUsersPointsCheckInsOrAccount_BR12_10() {
        TestUser user = createSignedInUser();
        checkInOk(user, place());
        long points = points(user);
        int checkIns = count("SELECT count(*) FROM checkin WHERE user_id = ?", user.id());
        adminOk(SUSPEND, vars("id", user.id().toString()));
        assertThat(points(user)).isEqualTo(points);
        assertThat(count("SELECT count(*) FROM checkin WHERE user_id = ?", user.id())).isEqualTo(checkIns);
        assertThat(count("SELECT count(*) FROM user_account WHERE id = ? AND suspended_at IS NOT NULL", user.id())).isEqualTo(1);
    }
}
