package com.gezgin.social;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * User search (BR-19.1, PRD section 10): Turkish-aware folding (i, dotted capital I, dotless i and I), prefix before contains,
 * a stable total order, exact pages, and exclusion of the viewer, blocked (both directions), suspended and unverified users
 * through the visibility policy's SQL predicates (BR-12.9, BR-12.10).
 */
class UserSearchIT extends SocialTestBase {

    private static final String FIELDS = "id username firstName lastName isPrivate isContentHidden viewerRelationship";

    private TestUser named(String firstName, String lastName, String username) {
        TestUser user = createSignedInUser();
        jdbc.update("UPDATE user_profile SET first_name = ?, last_name = ? WHERE user_id = ?", firstName, lastName,
                user.id());
        jdbc.update("UPDATE user_account SET username = ? WHERE id = ?", username, user.id());
        return user;
    }

    private GraphQlResponse search(TestUser viewer, String text, Integer first, String after) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("text", text);
        variables.put("first", first);
        variables.put("after", after);
        return graphql("""
                query($text: String!, $first: Int, $after: String) {
                  searchUsers(text: $text, first: $first, after: $after) {
                    edges { cursor node { %s } } pageInfo { hasNextPage endCursor } } }""".formatted(FIELDS),
                variables, token(viewer));
    }

    private List<String> usernames(GraphQlResponse response) {
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        return response.path("$.data.searchUsers.edges[*].node.username");
    }

    private List<String> usernames(TestUser viewer, String text) {
        return usernames(search(viewer, text, 50, null));
    }

    // ---- Turkish folding ----------------------------------------------------------------------

    @Test
    void theFourFormsOfTheLetterIMatchEachOther_BR_19_1() {
        TestUser viewer = createSignedInUser();
        named("Işık", "Demir", "isik_d");
        named("İpek", "Kaya", "ipek_k");
        named("ırmak", "Su", "irmak_s");
        named("Ilgaz", "Dağ", "ilgaz_d");

        // The capital dotted I and the dotless i find the plain i and the plain I, and the other way round.
        assertThat(usernames(viewer, "isik")).containsExactly("isik_d");
        assertThat(usernames(viewer, "ISIK")).containsExactly("isik_d");
        assertThat(usernames(viewer, "ışık")).containsExactly("isik_d");
        assertThat(usernames(viewer, "İŞİK")).containsExactly("isik_d");
        assertThat(usernames(viewer, "ipek")).containsExactly("ipek_k");
        assertThat(usernames(viewer, "IPEK")).containsExactly("ipek_k");
        assertThat(usernames(viewer, "ıpek")).containsExactly("ipek_k");
        assertThat(usernames(viewer, "İPEK")).containsExactly("ipek_k");
        assertThat(usernames(viewer, "irmak")).containsExactly("irmak_s");
        assertThat(usernames(viewer, "İRMAK")).containsExactly("irmak_s");
        assertThat(usernames(viewer, "Ilgaz")).containsExactly("ilgaz_d");
        assertThat(usernames(viewer, "ılgaz")).containsExactly("ilgaz_d");
    }

    @Test
    void turkishLettersMatchTheirPlainFormsInFirstNameLastNameAndFullName_BR_19_1() {
        TestUser viewer = createSignedInUser();
        named("Şükrü", "Çağlayan", "sc_user");
        named("Gül", "Öztürk", "go_user");

        assertThat(usernames(viewer, "sukru")).containsExactly("sc_user");
        assertThat(usernames(viewer, "ŞÜKRÜ")).containsExactly("sc_user");
        assertThat(usernames(viewer, "caglayan")).containsExactly("sc_user");
        assertThat(usernames(viewer, "ozturk")).containsExactly("go_user");
        assertThat(usernames(viewer, "ÖZTÜRK")).containsExactly("go_user");
        // A full name is matched across the first and last name.
        assertThat(usernames(viewer, "sukru cag")).containsExactly("sc_user");
        assertThat(usernames(viewer, "  GÜL   öztürk ")).containsExactly("go_user");
        // The username matches too, with folding.
        assertThat(usernames(viewer, "SC_USER")).containsExactly("sc_user");
    }

    @Test
    void likeWildcardsInTheTextAreLiteral() {
        TestUser viewer = createSignedInUser();
        named("Abe", "Cole", "abe_c");

        assertThat(usernames(viewer, "a_")).isEmpty();
        assertThat(usernames(viewer, "%b")).isEmpty();
        assertThat(usernames(viewer, "abe_")).containsExactly("abe_c");
    }

    // ---- ranking and pages --------------------------------------------------------------------

    @Test
    void prefixMatchesComeBeforeContainsMatchesThenUsernameThenId_BR_19_1() {
        TestUser viewer = createSignedInUser();
        named("Ayse", "Kaya", "zeta");        // prefix of the first name
        named("Maysa", "Demir", "alpha");     // contains only
        named("Deniz", "Aysun", "beta");      // prefix of the last name
        named("Kaysi", "Taş", "aaa");         // contains only, username first

        assertThat(usernames(viewer, "ays")).containsExactly("beta", "zeta", "aaa", "alpha");
    }

    @Test
    void pagesAreExactAndStableAndNeverShortBecauseOfHiddenUsers() {
        TestUser viewer = createSignedInUser();
        List<String> expected = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            String username = "page_%02d".formatted(i);
            TestUser user = named("Pagey", "Person" + i, username);
            if (i == 2 || i == 3) {
                arrangeBlock(viewer, user);          // blocked by the viewer
            } else if (i == 5) {
                arrangeBlock(user, viewer);          // blocked the viewer
            } else if (i == 6) {
                suspend(user);
            } else {
                expected.add(username);
            }
        }

        List<String> seen = new ArrayList<>();
        List<Integer> sizes = new ArrayList<>();
        String after = null;
        boolean last;
        do {
            GraphQlResponse page = search(viewer, "pagey", 2, after);
            List<String> names = usernames(page);
            sizes.add(names.size());
            seen.addAll(names);
            last = !(Boolean) page.path("$.data.searchUsers.pageInfo.hasNextPage");
            after = page.path("$.data.searchUsers.pageInfo.endCursor");
            assertThat(after).isNotNull();
        } while (!last);

        assertThat(seen).containsExactlyElementsOf(expected);
        assertThat(sizes).containsExactly(2, 2, 1);
        // The cursor of an edge continues right after that edge.
        GraphQlResponse all = search(viewer, "pagey", 50, null);
        String cursorOfFirst = all.path("$.data.searchUsers.edges[0].cursor");
        assertThat(usernames(search(viewer, "pagey", 50, cursorOfFirst)))
                .containsExactlyElementsOf(expected.subList(1, expected.size()));
    }

    @Test
    void anExactPageHasNoNextPage() {
        TestUser viewer = createSignedInUser();
        named("Exact", "One", "exact_1");
        named("Exact", "Two", "exact_2");

        GraphQlResponse page = search(viewer, "exact", 2, null);

        assertThat(usernames(page)).hasSize(2);
        assertThat((Boolean) page.path("$.data.searchUsers.pageInfo.hasNextPage")).isFalse();
    }

    // ---- who is listed -------------------------------------------------------------------------

    @Test
    void theViewerBlockedSuspendedAndUnverifiedUsersAreNotListed_BR_12_9_BR_12_10() {
        TestUser viewer = named("Zed", "Searcher", "zed_viewer");
        TestUser visible = named("Zed", "Visible", "zed_visible");
        TestUser blockedByViewer = named("Zed", "Blocked", "zed_blocked");
        TestUser blocksViewer = named("Zed", "Blocker", "zed_blocker");
        TestUser suspended = named("Zed", "Suspended", "zed_suspended");
        TestUser unverified = named("Zed", "Unverified", "zed_unverified");
        arrangeBlock(viewer, blockedByViewer);
        arrangeBlock(blocksViewer, viewer);
        suspend(suspended);
        jdbc.update("UPDATE user_account SET email_verified_at = NULL WHERE id = ?", unverified.id());

        GraphQlResponse response = search(viewer, "zed", 50, null);

        assertThat(usernames(response)).containsExactly("zed_visible");
        assertThat(response.body()).doesNotContain(blockedByViewer.id().toString(), blocksViewer.id().toString(),
                suspended.id().toString(), unverified.id().toString(), viewer.id().toString());
        // The block works in both directions: the blocker never finds the viewer either.
        assertThat(usernames(blocksViewer, "zed")).doesNotContain("zed_viewer");
        assertThat(usernames(visible, "zed")).contains("zed_viewer");
    }

    @Test
    void aPrivateUserIsListedWithBasicIdentityAndTheRelationshipForTheFollowButton_BR_12_7() {
        TestUser viewer = createSignedInUser();
        TestUser privateOne = named("Priv", "Ate", "priv_ate");
        makePrivate(privateOne);
        TestUser friend = named("Priv", "Friend", "priv_friend");
        arrangeFollow(viewer, friend);
        arrangeRequest(viewer, privateOne);

        GraphQlResponse response = search(viewer, "priv", 50, null);

        assertThat(usernames(response)).containsExactly("priv_ate", "priv_friend");
        assertThat((Boolean) response.path("$.data.searchUsers.edges[0].node.isPrivate")).isTrue();
        assertThat((Boolean) response.path("$.data.searchUsers.edges[0].node.isContentHidden")).isTrue();
        assertThat((String) response.path("$.data.searchUsers.edges[0].node.viewerRelationship")).isEqualTo("REQUESTED");
        assertThat((String) response.path("$.data.searchUsers.edges[1].node.viewerRelationship")).isEqualTo("FOLLOWING");
        assertThat((Boolean) response.path("$.data.searchUsers.edges[1].node.isContentHidden")).isFalse();
    }

    @Test
    void anUnblockedUserIsListedAgain() {
        TestUser viewer = createSignedInUser();
        TestUser other = named("Back", "Again", "back_again");
        arrangeBlock(viewer, other);
        assertThat(usernames(viewer, "back")).isEmpty();

        jdbc.update("DELETE FROM user_block");

        assertThat(usernames(viewer, "back")).containsExactly("back_again");
    }

    // ---- input and limits ----------------------------------------------------------------------

    @Test
    void textOutsideTwoToHundredCharactersAfterTrimmingIsRejected() {
        TestUser viewer = createSignedInUser();

        for (String text : new String[] {"", " ", "a", "  a  ", "x".repeat(101)}) {
            GraphQlResponse response = search(viewer, text, null, null);
            assertThat(response.errorCode()).as("text of %d characters", text.length()).isEqualTo("VALIDATION_FAILED");
            assertThat((String) response.path("$.errors[0].extensions.fields[0].field")).isEqualTo("text");
        }
        assertThat(search(viewer, "ab", null, null).errorCodeOrNull()).isNull();
        assertThat(search(viewer, "x".repeat(100), null, null).errorCodeOrNull()).isNull();
    }

    @Test
    void thePageSizeAndTheCursorAreValidated() {
        TestUser viewer = createSignedInUser();

        for (int first : new int[] {0, -1, 51}) {
            GraphQlResponse response = search(viewer, "ab", first, null);
            assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
            assertThat((String) response.path("$.errors[0].extensions.fields[0].field")).isEqualTo("first");
        }
        String wrongTie = Base64.getUrlEncoder().withoutPadding().encodeToString("r1|0|eA|eQ".getBytes());
        for (String cursor : new String[] {"x", "!!!", "cjF8MXw", wrongTie}) {
            GraphQlResponse response = search(viewer, "ab", 5, cursor);
            assertThat(response.errorCode()).as(cursor).isEqualTo("VALIDATION_FAILED");
            assertThat((String) response.path("$.errors[0].extensions.fields[0].field")).isEqualTo("after");
        }
    }

    @Test
    void searchesAreRateLimitedPerUserAndInvalidOnesAreNotCounted() {
        TestUser viewer = createSignedInUser();
        TestUser other = createSignedInUser();
        for (int i = 0; i < 20; i++) {
            search(viewer, "a", null, null);        // invalid: not counted
        }

        for (int i = 0; i < 60; i++) {
            assertThat(search(viewer, "ab", 1, null).errorCodeOrNull()).as("request %d", i).isNull();
        }
        GraphQlResponse limited = search(viewer, "ab", 1, null);

        assertThat(limited.errorCode()).isEqualTo("RATE_LIMITED");
        assertThat((Number) limited.path("$.errors[0].extensions.retryAfterSeconds")).isNotNull();
        assertThat(search(other, "ab", 1, null).errorCodeOrNull()).isNull();
    }
}
