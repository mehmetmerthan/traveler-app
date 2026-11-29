package com.gezgin.feed;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The home feed (FEED-1, BR-13.1, BR-13.2): who is in it, the order, the exact pages and the stability of the keyset
 * cursor while new check-ins arrive (D-065: the mobile app merges refreshes by position).
 */
class HomeFeedIT extends FeedTestBase {

    @Test
    void theFeedHoldsTheViewersOwnAndTheFollowedUsersCheckInsNewestFirst_BR13_1() {
        TestUser viewer = createSignedInUser();
        TestUser followed = createSignedInUser();
        TestUser stranger = createSignedInUser();
        arrangeFollow(viewer, followed);
        UUID first = checkIn(followed);
        UUID second = checkIn(viewer);
        checkIn(stranger);
        UUID third = checkIn(followed);

        GraphQlResponse response = feed(viewer, null, null);

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat(ids(response, "homeFeed")).containsExactly(third.toString(), second.toString(), first.toString());
        assertThat((Boolean) response.path("$.data.homeFeed.pageInfo.hasNextPage")).isFalse();
    }

    @Test
    void aFollowerWhoseFollowIsApprovedSeesAPrivateAccountButAStrangerDoesNot_BR13_2() {
        TestUser viewer = createSignedInUser();
        TestUser outsider = createSignedInUser();
        TestUser owner = privateUser();
        arrangeFollow(viewer, owner);
        UUID checkIn = checkIn(owner);

        assertThat(ids(feed(viewer, null, null), "homeFeed")).containsExactly(checkIn.toString());
        // A stale follow row of a user who is not an approved follower cannot exist; a pending request is not a follow.
        jdbc.update("INSERT INTO follow_request (requester_id, target_id, created_at) VALUES (?, ?, now())",
                outsider.id(), owner.id());
        assertThat(ids(feed(outsider, null, null), "homeFeed")).isEmpty();
    }

    @Test
    void aViewerWhoFollowsNobodyAndNeverCheckedInGetsAnEmptyConnection_FEED_8() {
        TestUser viewer = createSignedInUser();

        GraphQlResponse response = feed(viewer, null, null);

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat((List<?>) response.path("$.data.homeFeed.edges")).isEmpty();
        assertThat((Boolean) response.path("$.data.homeFeed.pageInfo.hasNextPage")).isFalse();
        assertThat(response.value("$.data.homeFeed.pageInfo.endCursor")).isNull();
    }

    @Test
    void deletedBlockedAndSuspendedAuthorsAreLeftOut_BR13_1_BR12_9() {
        TestUser viewer = createSignedInUser();
        TestUser kept = createSignedInUser();
        TestUser deleter = createSignedInUser();
        TestUser blockedByViewer = createSignedInUser();
        TestUser blocksViewer = createSignedInUser();
        TestUser suspended = createSignedInUser();
        for (TestUser user : List.of(kept, deleter, blockedByViewer, blocksViewer, suspended)) {
            arrangeFollow(viewer, user);
        }
        UUID keptCheckIn = checkIn(kept);
        UUID deleted = checkIn(deleter);
        checkIn(blockedByViewer);
        checkIn(blocksViewer);
        checkIn(suspended);
        deleteCheckIn(deleter, deleted);
        // Stale follow rows stay in place on purpose: the policy, not the graph, must hide these authors.
        arrangeBlock(viewer, blockedByViewer);
        arrangeBlock(blocksViewer, viewer);
        suspend(suspended);

        GraphQlResponse response = feed(viewer, null, null);

        assertThat(ids(response, "homeFeed")).containsExactly(keptCheckIn.toString());
    }

    @Test
    void anAuthorWhoSwitchedToPrivateStaysVisibleToApprovedFollowersOnly_BR13_2() {
        TestUser viewer = createSignedInUser();
        TestUser owner = createSignedInUser();
        arrangeFollow(viewer, owner);
        UUID checkIn = checkIn(owner);
        makePrivate(owner);

        assertThat(ids(feed(viewer, null, null), "homeFeed")).containsExactly(checkIn.toString());
        jdbc.update("DELETE FROM user_follow WHERE follower_id = ?", viewer.id());
        assertThat(ids(feed(viewer, null, null), "homeFeed")).isEmpty();
    }

    @Test
    void pagesAreExactAndFullWhateverHiddenCheckInsLieBetween_D066() {
        TestUser viewer = createSignedInUser();
        TestUser visible = createSignedInUser();
        TestUser hidden = createSignedInUser();
        arrangeFollow(viewer, visible);
        arrangeFollow(viewer, hidden);
        arrangeBlock(viewer, hidden);
        List<UUID> expected = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            expected.add(0, checkIn(visible));
            checkIn(hidden);
            checkIn(hidden);
        }

        GraphQlResponse one = feed(viewer, 3, null);
        GraphQlResponse two = feed(viewer, 3, one.path("$.data.homeFeed.pageInfo.endCursor"));
        GraphQlResponse three = feed(viewer, 3, two.path("$.data.homeFeed.pageInfo.endCursor"));

        assertThat(ids(one, "homeFeed")).containsExactlyElementsOf(strings(expected.subList(0, 3).toArray(UUID[]::new)));
        assertThat(ids(two, "homeFeed")).containsExactlyElementsOf(strings(expected.subList(3, 6).toArray(UUID[]::new)));
        assertThat(ids(three, "homeFeed")).containsExactly(expected.get(6).toString());
        assertThat((Boolean) one.path("$.data.homeFeed.pageInfo.hasNextPage")).isTrue();
        assertThat((Boolean) two.path("$.data.homeFeed.pageInfo.hasNextPage")).isTrue();
        assertThat((Boolean) three.path("$.data.homeFeed.pageInfo.hasNextPage")).isFalse();
    }

    @Test
    void anExactMultipleOfThePageSizeHasNoNextPage() {
        TestUser viewer = createSignedInUser();
        for (int i = 0; i < 4; i++) {
            checkIn(viewer);
        }

        GraphQlResponse one = feed(viewer, 2, null);
        GraphQlResponse two = feed(viewer, 2, one.path("$.data.homeFeed.pageInfo.endCursor"));

        assertThat((Boolean) one.path("$.data.homeFeed.pageInfo.hasNextPage")).isTrue();
        assertThat(ids(two, "homeFeed")).hasSize(2);
        assertThat((Boolean) two.path("$.data.homeFeed.pageInfo.hasNextPage")).isFalse();
    }

    @Test
    void newCheckInsArrivingBetweenPagesNeverRepeatOrSkipARow_D065() {
        TestUser viewer = createSignedInUser();
        TestUser followed = createSignedInUser();
        arrangeFollow(viewer, followed);
        List<UUID> original = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            original.add(0, checkIn(i % 2 == 0 ? followed : viewer));
        }

        GraphQlResponse one = feed(viewer, 3, null);
        // Two new check-ins arrive, then one of the already listed rows is deleted by its author.
        UUID newer1 = checkIn(followed);
        UUID newer2 = checkIn(viewer);
        deleteCheckIn(viewer, original.get(1));
        GraphQlResponse two = feed(viewer, 3, one.path("$.data.homeFeed.pageInfo.endCursor"));
        GraphQlResponse three = feed(viewer, 3, two.path("$.data.homeFeed.pageInfo.endCursor"));

        List<String> seen = new ArrayList<>(ids(one, "homeFeed"));
        seen.addAll(ids(two, "homeFeed"));
        seen.addAll(ids(three, "homeFeed"));
        assertThat(seen).doesNotHaveDuplicates().doesNotContain(newer1.toString(), newer2.toString());
        // Everything that was behind the cursor and still exists comes out exactly once, in order.
        List<String> behind = new ArrayList<>(strings(original.subList(3, 7).toArray(UUID[]::new)));
        assertThat(seen.subList(3, seen.size())).containsExactlyElementsOf(behind);
        // A fresh first page starts with the new rows.
        assertThat(ids(feed(viewer, 2, null), "homeFeed")).containsExactly(newer2.toString(), newer1.toString());
    }

    @Test
    void checkInsWithTheSameTimeAreOrderedByIdAndPageAcrossTheTie() {
        TestUser viewer = createSignedInUser();
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            ids.add(checkIn(viewer));
        }
        jdbc.update("UPDATE checkin SET created_at = ? WHERE user_id = ?", java.time.OffsetDateTime.ofInstant(clock.instant(),
                java.time.ZoneOffset.UTC), viewer.id());
        List<String> expected = jdbc.queryForList("SELECT id::text FROM checkin WHERE user_id = ? ORDER BY id DESC",
                String.class, viewer.id());

        GraphQlResponse one = feed(viewer, 2, null);
        GraphQlResponse two = feed(viewer, 2, one.path("$.data.homeFeed.pageInfo.endCursor"));
        GraphQlResponse three = feed(viewer, 2, two.path("$.data.homeFeed.pageInfo.endCursor"));

        List<String> seen = new ArrayList<>(ids(one, "homeFeed"));
        seen.addAll(ids(two, "homeFeed"));
        seen.addAll(ids(three, "homeFeed"));
        assertThat(seen).containsExactlyElementsOf(expected);
    }

    @Test
    void theFeedCarriesTheViewersLikeAndTheCounters_BR14_1() {
        TestUser viewer = createSignedInUser();
        TestUser followed = createSignedInUser();
        arrangeFollow(viewer, followed);
        UUID liked = checkIn(followed);
        UUID plain = checkIn(followed);
        assertThat(like(viewer, liked).value("$.errors")).isNull();
        assertThat(comment(followed, liked, "hello").value("$.errors")).isNull();

        GraphQlResponse response = feed(viewer, null, null);

        assertThat(ids(response, "homeFeed")).containsExactly(plain.toString(), liked.toString());
        assertThat((Boolean) response.path("$.data.homeFeed.edges[0].node.viewerHasLiked")).isFalse();
        assertThat((Boolean) response.path("$.data.homeFeed.edges[1].node.viewerHasLiked")).isTrue();
        assertThat((Integer) response.path("$.data.homeFeed.edges[1].node.likeCount")).isEqualTo(1);
        assertThat((Integer) response.path("$.data.homeFeed.edges[1].node.commentCount")).isEqualTo(1);
        assertThat((Boolean) response.path("$.data.homeFeed.edges[1].node.viewerCanDelete")).isFalse();
    }

    @Test
    void argumentsAreValidated() {
        TestUser viewer = createSignedInUser();

        for (int first : new int[] {0, -1, 51}) {
            GraphQlResponse response = feed(viewer, first, null);
            assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
            assertThat((String) response.path("$.errors[0].extensions.fields[0].field")).isEqualTo("first");
        }
        GraphQlResponse badCursor = feed(viewer, 10, "not-a-cursor");
        assertThat(badCursor.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat((String) badCursor.path("$.errors[0].extensions.fields[0].field")).isEqualTo("after");
        assertThat(feed(viewer, 50, null).value("$.errors")).isNull();
        assertThat(graphql("{ homeFeed { edges { cursor } } }").errorCode()).isEqualTo("UNAUTHENTICATED");
    }
}
