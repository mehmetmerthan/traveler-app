package com.gezgin.feed;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Likes and the likers list (BR-14.1, BR-14.2, BR-13.4, BR-12.9, BR-6.7). */
class LikesIT extends FeedTestBase {

    @Test
    void aLikeCountsOnceAndTheAnswerCarriesTheNewState_BR14_1() {
        TestUser owner = createSignedInUser();
        TestUser fan = createSignedInUser();
        UUID checkIn = checkIn(owner);

        GraphQlResponse first = like(fan, checkIn);
        GraphQlResponse again = like(fan, checkIn);

        assertThat(first.value("$.errors")).as(first.body()).isNull();
        assertThat((Integer) first.path("$.data.likeCheckIn.checkIn.likeCount")).isEqualTo(1);
        assertThat((Boolean) first.path("$.data.likeCheckIn.checkIn.viewerHasLiked")).isTrue();
        assertThat(again.body()).isEqualTo(first.body());
        assertThat(count("SELECT count(*) FROM checkin_like WHERE checkin_id = ?", checkIn)).isEqualTo(1);
        assertThat(count("SELECT like_count FROM checkin WHERE id = ?", checkIn)).isEqualTo(1);
        // The other viewers see the count, not a like of their own.
        GraphQlResponse seenByOwner = graphql("{ checkIn(id: \"%s\") { likeCount viewerHasLiked } }".formatted(checkIn),
                token(owner));
        assertThat((Integer) seenByOwner.path("$.data.checkIn.likeCount")).isEqualTo(1);
        assertThat((Boolean) seenByOwner.path("$.data.checkIn.viewerHasLiked")).isFalse();
    }

    @Test
    void unlikeIsIdempotentAndWithoutALikeChangesNothing_BR14_1() {
        TestUser owner = createSignedInUser();
        TestUser fan = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID checkIn = checkIn(owner);
        like(other, checkIn);
        like(fan, checkIn);

        GraphQlResponse removed = unlike(fan, checkIn);
        GraphQlResponse again = unlike(fan, checkIn);
        GraphQlResponse never = unlike(owner, checkIn);

        assertThat((Integer) removed.path("$.data.unlikeCheckIn.checkIn.likeCount")).isEqualTo(1);
        assertThat((Boolean) removed.path("$.data.unlikeCheckIn.checkIn.viewerHasLiked")).isFalse();
        assertThat(again.body()).isEqualTo(removed.body());
        assertThat(never.value("$.errors")).isNull();
        assertThat(count("SELECT like_count FROM checkin WHERE id = ?", checkIn)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM checkin_like WHERE checkin_id = ?", checkIn)).isEqualTo(1);
        // A like can be given again after it was taken back.
        assertThat((Integer) like(fan, checkIn).path("$.data.likeCheckIn.checkIn.likeCount")).isEqualTo(2);
        assertCountersMatchRows();
    }

    @Test
    void eventsAreOnlyForRowsThatReallyChangedAndNeverForTheOwnersOwnCheckIn_BR14_2_BR15_2() {
        TestUser owner = createSignedInUser();
        TestUser fan = createSignedInUser();
        UUID checkIn = checkIn(owner);

        like(fan, checkIn);
        like(fan, checkIn);
        like(owner, checkIn); // the owner may like their own check-in
        unlike(owner, checkIn);
        unlike(fan, checkIn);
        unlike(fan, checkIn);

        assertThat(events.liked).hasSize(1);
        assertThat(events.liked.get(0).checkInId()).isEqualTo(checkIn);
        assertThat(events.liked.get(0).ownerId()).isEqualTo(owner.id());
        assertThat(events.liked.get(0).likerId()).isEqualTo(fan.id());
        assertThat(events.unliked).hasSize(1);
        assertThat(events.unliked.get(0).likerId()).isEqualTo(fan.id());
        assertThat(count("SELECT like_count FROM checkin WHERE id = ?", checkIn)).isZero();
    }

    @Test
    void theOwnerMayLikeTheirOwnCheckIn_BR14_2() {
        TestUser owner = createSignedInUser();
        UUID checkIn = checkIn(owner);

        GraphQlResponse response = like(owner, checkIn);

        assertThat((Integer) response.path("$.data.likeCheckIn.checkIn.likeCount")).isEqualTo(1);
        assertThat((Boolean) response.path("$.data.likeCheckIn.checkIn.viewerHasLiked")).isTrue();
        assertThat(events.liked).isEmpty();
    }

    @Test
    void aHiddenDeletedOrUnknownCheckInCannotBeLikedOrUnliked_BR13_4() {
        TestUser viewer = createSignedInUser();
        TestUser privateOwner = privateUser();
        TestUser blocksViewer = createSignedInUser();
        TestUser blockedByViewer = createSignedInUser();
        TestUser suspended = createSignedInUser();
        TestUser deleter = createSignedInUser();
        UUID privateCheckIn = checkIn(privateOwner);
        UUID blocksCheckIn = checkIn(blocksViewer);
        UUID blockedCheckIn = checkIn(blockedByViewer);
        UUID suspendedCheckIn = checkIn(suspended);
        UUID deletedCheckIn = checkIn(deleter);
        deleteCheckIn(deleter, deletedCheckIn);
        arrangeBlock(blocksViewer, viewer);
        arrangeBlock(viewer, blockedByViewer);
        suspend(suspended);

        for (UUID id : List.of(privateCheckIn, blocksCheckIn, blockedCheckIn, suspendedCheckIn, deletedCheckIn,
                UUID.randomUUID())) {
            assertThat(like(viewer, id).errorCode()).as("like %s", id).isEqualTo("NOT_FOUND");
            assertThat(unlike(viewer, id).errorCode()).as("unlike %s", id).isEqualTo("NOT_FOUND");
        }
        assertThat(count("SELECT count(*) FROM checkin_like")).isZero();
        assertThat(events.liked).isEmpty();
        // The answer for a hidden check-in is the same as for an unknown one.
        assertThat(like(viewer, privateCheckIn).path("$.errors[0].message").toString())
                .isEqualTo(like(viewer, UUID.randomUUID()).path("$.errors[0].message").toString());
    }

    @Test
    void aMalformedIdIsAFormatViolation() {
        TestUser viewer = createSignedInUser();

        GraphQlResponse response = graphql("mutation { likeCheckIn(input: { checkInId: \"nope\" }) { checkIn { id } } }",
                token(viewer));

        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat((String) response.path("$.errors[0].extensions.fields[0].field")).isEqualTo("checkInId");
        assertThat((String) response.path("$.errors[0].extensions.fields[0].rule")).isEqualTo("Format");
    }

    @Test
    void anApprovedFollowerMayLikeAPrivateCheckInAndAStrangerMayNot_BR13_4() {
        TestUser owner = privateUser();
        TestUser follower = createSignedInUser();
        TestUser stranger = createSignedInUser();
        arrangeFollow(follower, owner);
        UUID checkIn = checkIn(owner);

        assertThat(like(follower, checkIn).value("$.errors")).isNull();
        assertThat(like(stranger, checkIn).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(likers(stranger, checkIn, null, null).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(ids(likers(follower, checkIn, null, null), "checkInLikers")).containsExactly(follower.id().toString());
    }

    @Test
    void likersAreListedMostRecentFirstWithAStableCursor_BR13_4() {
        TestUser owner = createSignedInUser();
        UUID checkIn = checkIn(owner);
        List<TestUser> fans = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            TestUser fan = createSignedInUser();
            fans.add(0, fan);
            clock.advance(java.time.Duration.ofSeconds(1));
            assertThat(like(fan, checkIn).value("$.errors")).isNull();
        }

        GraphQlResponse one = likers(owner, checkIn, 2, null);
        // A later like arrives between the pages: it is newer than everything listed and does not shift the next page.
        TestUser late = createSignedInUser();
        clock.advance(java.time.Duration.ofSeconds(1));
        like(late, checkIn);
        GraphQlResponse two = likers(owner, checkIn, 2, one.path("$.data.checkInLikers.pageInfo.endCursor"));
        GraphQlResponse three = likers(owner, checkIn, 2, two.path("$.data.checkInLikers.pageInfo.endCursor"));

        assertThat(ids(one, "checkInLikers")).containsExactly(fans.get(0).id().toString(), fans.get(1).id().toString());
        assertThat(ids(two, "checkInLikers")).containsExactly(fans.get(2).id().toString(), fans.get(3).id().toString());
        assertThat(ids(three, "checkInLikers")).containsExactly(fans.get(4).id().toString());
        assertThat((Boolean) one.path("$.data.checkInLikers.pageInfo.hasNextPage")).isTrue();
        assertThat((Boolean) three.path("$.data.checkInLikers.pageInfo.hasNextPage")).isFalse();
        assertThat(ids(likers(owner, checkIn, null, null), "checkInLikers")).hasSize(6).startsWith(late.id().toString());
    }

    @Test
    void likersLeaveOutBlockedAndSuspendedUsersWhileTheCountKeepsThem_BR12_9_D064() {
        TestUser owner = createSignedInUser();
        TestUser viewer = createSignedInUser();
        TestUser plain = createSignedInUser();
        TestUser blockedByViewer = createSignedInUser();
        TestUser blocksViewer = createSignedInUser();
        TestUser suspended = createSignedInUser();
        TestUser privateFan = privateUser();
        UUID checkIn = checkIn(owner);
        for (TestUser fan : List.of(plain, blockedByViewer, blocksViewer, suspended, privateFan, viewer)) {
            clock.advance(java.time.Duration.ofSeconds(1));
            assertThat(like(fan, checkIn).value("$.errors")).isNull();
        }
        arrangeBlock(viewer, blockedByViewer);
        arrangeBlock(blocksViewer, viewer);
        suspend(suspended);

        GraphQlResponse small = likers(viewer, checkIn, 2, null);
        GraphQlResponse all = likers(viewer, checkIn, null, null);

        // Pages are filled from visible likers only: two per page though hidden ones lie between them.
        assertThat(ids(small, "checkInLikers")).containsExactly(viewer.id().toString(), privateFan.id().toString());
        assertThat((Boolean) small.path("$.data.checkInLikers.pageInfo.hasNextPage")).isTrue();
        assertThat(ids(all, "checkInLikers")).containsExactly(viewer.id().toString(), privateFan.id().toString(),
                plain.id().toString());
        // The counter is the maintained count and may exceed the list.
        GraphQlResponse count = graphql("{ checkIn(id: \"%s\") { likeCount } }".formatted(checkIn), token(viewer));
        assertThat((Integer) count.path("$.data.checkIn.likeCount")).isEqualTo(6);
        // And the other direction: the blocked liker does not see the viewer either.
        assertThat(ids(likers(blocksViewer, checkIn, null, null), "checkInLikers")).doesNotContain(viewer.id().toString());
    }

    @Test
    void blockingHidesLikesBetweenThePairInBothDirectionsAndUnblockingBringsThemBack_BR12_9() {
        TestUser a = createSignedInUser();
        TestUser b = createSignedInUser();
        TestUser watcher = createSignedInUser();
        UUID ofA = checkIn(a);
        UUID ofWatcher = checkIn(watcher);
        like(b, ofWatcher);
        like(a, ofWatcher);

        arrangeBlock(a, b);

        // Neither can see the other's check-ins, likes or like the other's content.
        assertThat(like(a, checkIn(b)).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(like(b, ofA).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(ids(likers(a, ofWatcher, null, null), "checkInLikers")).containsExactly(a.id().toString());
        assertThat(ids(likers(b, ofWatcher, null, null), "checkInLikers")).containsExactly(b.id().toString());
        assertThat(ids(likers(watcher, ofWatcher, null, null), "checkInLikers"))
                .containsExactlyInAnyOrder(a.id().toString(), b.id().toString());
        // The rows stay (a block deletes no like) and so do the counters.
        assertThat(count("SELECT like_count FROM checkin WHERE id = ?", ofWatcher)).isEqualTo(2);

        jdbc.update("DELETE FROM user_block");
        assertThat(ids(likers(a, ofWatcher, null, null), "checkInLikers"))
                .containsExactlyInAnyOrder(a.id().toString(), b.id().toString());
    }

    @Test
    void aDeletedCheckInKeepsInertRowsThatNoReadReaches_BR6_7() {
        TestUser owner = createSignedInUser();
        TestUser fan = createSignedInUser();
        UUID checkIn = checkIn(owner);
        like(fan, checkIn);
        comment(fan, checkIn, "nice");
        deleteCheckIn(owner, checkIn);

        assertThat(like(fan, checkIn).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(unlike(fan, checkIn).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(likers(fan, checkIn, null, null).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(comments(fan, checkIn, null, null).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(comment(fan, checkIn, "again").errorCode()).isEqualTo("NOT_FOUND");
        assertThat(graphql("{ checkIn(id: \"%s\") { id } }".formatted(checkIn), token(fan)).errorCode())
                .isEqualTo("NOT_FOUND");
        assertThat(ids(feed(fan, null, null), "homeFeed")).isEmpty();
        // The rows are inert and the counters still equal them.
        assertThat(count("SELECT count(*) FROM checkin_like WHERE checkin_id = ?", checkIn)).isEqualTo(1);
        assertCountersMatchRows();
    }

    @Test
    void viewerHasLikedIsRightInTheJournalAndThePlaceListToo() {
        TestUser owner = createSignedInUser();
        TestUser fan = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID place = place();
        UUID liked = checkIn(owner, place);
        UUID plain = checkIn(owner, place);
        like(fan, liked);

        String journal = "{ userCheckIns(userId: \"%s\") { edges { node { id viewerHasLiked } } } }".formatted(owner.id());
        String atPlace = "{ placeCheckIns(placeId: \"%s\") { edges { node { id viewerHasLiked } } } }".formatted(place);
        for (String root : new String[] {"userCheckIns", "placeCheckIns"}) {
            String document = root.equals("userCheckIns") ? journal : atPlace;
            GraphQlResponse forFan = graphql(document, token(fan));
            GraphQlResponse forOther = graphql(document, token(other));
            // Newest first: plain, then liked.
            assertThat(ids(forFan, root)).containsExactly(plain.toString(), liked.toString());
            assertThat((List<Boolean>) forFan.path("$.data." + root + ".edges[*].node.viewerHasLiked"))
                    .containsExactly(false, true);
            assertThat((List<Boolean>) forOther.path("$.data." + root + ".edges[*].node.viewerHasLiked"))
                    .containsExactly(false, false);
        }
    }

    @Test
    void tokensAreRequired() {
        UUID id = UUID.randomUUID();

        assertThat(graphql("mutation { likeCheckIn(input: { checkInId: \"%s\" }) { checkIn { id } } }".formatted(id))
                .errorCode()).isEqualTo("UNAUTHENTICATED");
        assertThat(graphql("{ checkInLikers(checkInId: \"%s\") { edges { cursor } } }".formatted(id)).errorCode())
                .isEqualTo("UNAUTHENTICATED");
    }
}
