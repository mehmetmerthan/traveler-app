package com.gezgin.social;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Blocking and unblocking, in both directions (BR-12.9, PRD section 15, D-064). */
class BlockIT extends SocialTestBase {

    private void assertOk(GraphQlResponse response) {
        assertThat(response.value("$.errors")).as(response.body()).isNull();
    }

    private GraphQlResponse blockedUsers(TestUser viewer, Integer first, String after) {
        java.util.Map<String, Object> variables = new java.util.HashMap<>();
        variables.put("first", first);
        variables.put("after", after);
        return graphql("""
                query($first: Int, $after: String) { blockedUsers(first: $first, after: $after) {
                  edges { cursor node { id username firstName lastName avatar { id url } blockedAt } }
                  pageInfo { hasNextPage endCursor } } }""", variables, token(viewer));
    }

    // ---- the effects of a block ----------------------------------------------------------------------

    @Test
    void blockingRemovesFollowsAndRequestsInBothDirectionsAndFixesTheCounters_BR12_9() {
        TestUser alice = createSignedInUser();
        TestUser bob = createSignedInUser();
        follow(alice, bob);
        follow(bob, alice);
        TestUser privateCarol = privateUser();
        follow(alice, privateCarol);
        TestUser privateDave = privateUser();
        makePrivate(alice);
        follow(privateDave, alice);

        GraphQlResponse blockBob = block(alice, bob);
        GraphQlResponse blockCarol = block(alice, privateCarol);
        GraphQlResponse blockDave = block(alice, privateDave);

        assertOk(blockBob);
        assertOk(blockCarol);
        assertOk(blockDave);
        assertThat((Boolean) blockBob.path("$.data.blockUser.isBlocked")).isTrue();
        assertThat((String) blockBob.path("$.data.blockUser.userId")).isEqualTo(bob.id().toString());
        assertThat(blocked(alice, bob)).isTrue();
        assertThat(follows(alice, bob)).isFalse();
        assertThat(follows(bob, alice)).isFalse();
        assertThat(requested(alice, privateCarol)).isFalse();
        assertThat(requested(privateDave, alice)).isFalse();
        assertThat(count("SELECT count(*) FROM follow_request")).isZero();
        assertThat((Integer) blockCarol.path("$.data.blockUser.viewer.followingCount")).isZero();
        assertThat((Integer) blockDave.path("$.data.blockUser.viewer.followersCount")).isZero();
        assertCountersMatchTheFollows();
        // The block row is the blocker's alone: the other side has none.
        assertThat(blocked(bob, alice)).isFalse();
    }

    @Test
    void blockingIsIdempotentAndABlockedByTheOtherUserIsNotFound_D064() {
        TestUser alice = createSignedInUser();
        TestUser bob = createSignedInUser();

        assertOk(block(alice, bob));
        assertOk(block(alice, bob));

        assertThat(count("SELECT count(*) FROM user_block")).isEqualTo(1);
        // Bob is blocked by alice, so for bob alice does not exist: blocking her is NOT_FOUND, like an unknown user.
        assertThat(block(bob, alice).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(blocked(bob, alice)).isFalse();
    }

    @Test
    void aBlockedUserDoesNotExistInEitherDirectionAnywhere_BR12_9() {
        TestUser alice = createSignedInUser();
        TestUser bob = createSignedInUser();
        UUID place = place();
        Posted bobsPost = checkInWithPhoto(bob, place);
        Posted alicesPost = checkInWithPhoto(alice, place);
        String bobsAvatar = setAvatar(bob);
        block(alice, bob);

        for (TestUser[] pair : new TestUser[][] {{alice, bob}, {bob, alice}}) {
            TestUser viewer = pair[0];
            TestUser other = pair[1];
            String who = viewer == alice ? "alice sees bob" : "bob sees alice";
            assertThat(user(viewer, other).errorCode()).as(who + ": user").isEqualTo("NOT_FOUND");
            assertThat(graphql("query($u: String!) { user(username: $u) { id } }",
                    Map.of("u", username(other)), token(viewer)).errorCode()).as(who + ": by username")
                    .isEqualTo("NOT_FOUND");
            assertThat(follow(viewer, other).errorCode()).as(who + ": follow").isEqualTo("NOT_FOUND");
            assertThat(unfollow(viewer, other).errorCode()).as(who + ": unfollow").isEqualTo("NOT_FOUND");
            assertThat(removeFollower(viewer, other).errorCode()).as(who + ": remove").isEqualTo("NOT_FOUND");
            assertThat(accept(viewer, other).errorCode()).as(who + ": accept").isEqualTo("NOT_FOUND");
            assertThat(people("followers", viewer, other, null, null).errorCode()).as(who + ": followers")
                    .isEqualTo("NOT_FOUND");
            assertThat(people("following", viewer, other, null, null).errorCode()).as(who + ": following")
                    .isEqualTo("NOT_FOUND");
            assertThat(graphql("{ userCheckIns(userId: \"%s\") { edges { cursor } } }".formatted(other.id()),
                    token(viewer)).errorCode()).as(who + ": userCheckIns").isEqualTo("NOT_FOUND");
            assertThat(graphql("{ visitedPlaces(userId: \"%s\") { placeId } }".formatted(other.id()),
                    token(viewer)).errorCode()).as(who + ": visitedPlaces").isEqualTo("NOT_FOUND");
            assertThat(graphql("{ visitedRegions(userId: \"%s\") { cities { key } } }".formatted(other.id()),
                    token(viewer)).errorCode()).as(who + ": visitedRegions").isEqualTo("NOT_FOUND");
            UUID otherPost = viewer == alice ? bobsPost.checkInId() : alicesPost.checkInId();
            assertThat(graphql("{ checkIn(id: \"%s\") { id } }".formatted(otherPost), token(viewer)).errorCode())
                    .as(who + ": checkIn").isEqualTo("NOT_FOUND");
            GraphQlResponse atPlace = graphql("{ placeCheckIns(placeId: \"%s\") { edges { node { id } } } }"
                    .formatted(place), token(viewer));
            assertOk(atPlace);
            List<String> visible = atPlace.path("$.data.placeCheckIns.edges[*].node.id");
            assertThat(visible).as(who + ": place check-ins").containsExactly(
                    (viewer == alice ? alicesPost : bobsPost).checkInId().toString());
        }
        // Photos and avatars: bob cannot fetch anything of alice, alice cannot fetch bob's photo; the blocker may still
        // fetch the avatar, which the blocked list shows.
        assertThat(download(token(alice), bobsPost.photoUrl()).status()).isEqualTo(404);
        assertThat(download(token(bob), alicesPost.photoUrl()).status()).isEqualTo(404);
        assertThat(download(token(alice), bobsAvatar).status()).as("the blocker sees the avatar of the blocked list")
                .isEqualTo(200);
        assertThat(download(token(createSignedInUser()), bobsAvatar).status()).isEqualTo(200);
    }

    private String username(TestUser user) {
        return jdbc.queryForObject("SELECT username FROM user_account WHERE id = ?", String.class, user.id());
    }

    @Test
    void theBlockedUsersAvatarIsHiddenFromTheUserWhoWasBlockedByThem_BR12_9() {
        TestUser alice = createSignedInUser();
        TestUser bob = createSignedInUser();
        String alicesAvatar = setAvatar(alice);
        assertThat(download(token(bob), alicesAvatar).status()).isEqualTo(200);

        block(alice, bob);

        assertThat(download(token(bob), alicesAvatar).status()).isEqualTo(404);
        assertThat(download(token(alice), alicesAvatar).status()).isEqualTo(200);
    }

    @Test
    void theFollowerListOfAThirdUserHidesABlockedUserFromBothSidesAndKeepsPagesFull_BR12_9() {
        TestUser owner = createSignedInUser();
        List<TestUser> followers = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            TestUser follower = createSignedInUser();
            followers.add(follower);
            follow(follower, owner);
            clock.advance(Duration.ofSeconds(1));
        }
        TestUser alice = followers.get(0);
        TestUser bob = followers.get(2);
        TestUser carol = followers.get(3);
        block(alice, bob);

        GraphQlResponse asAlice = people("followers", alice, owner, 2, null);
        GraphQlResponse asBob = people("followers", bob, owner, 2, null);
        GraphQlResponse asCarol = people("followers", carol, owner, 4, null);

        // Newest first: carol, bob, followers[1], alice. Alice does not see bob, bob does not see alice.
        assertThat(userIds(asAlice, "followers")).containsExactly(carol.id().toString(), followers.get(1).id().toString());
        assertThat((Boolean) asAlice.path("$.data.followers.pageInfo.hasNextPage")).isTrue();
        assertThat(userIds(people("followers", alice, owner, 5, asAlice.path("$.data.followers.pageInfo.endCursor")),
                "followers")).containsExactly(alice.id().toString());
        assertThat(userIds(asBob, "followers")).containsExactly(carol.id().toString(), bob.id().toString());
        assertThat(userIds(asBob, "followers")).doesNotContain(alice.id().toString());
        assertThat(userIds(asCarol, "followers")).hasSize(4);
    }

    // ---- unblock -------------------------------------------------------------------------------------

    @Test
    void unblockingRestoresNothingButTheUserIsVisibleAgain_BR12_9() {
        TestUser alice = createSignedInUser();
        TestUser bob = createSignedInUser();
        follow(alice, bob);
        block(alice, bob);

        GraphQlResponse response = unblock(alice, bob);

        assertOk(response);
        assertThat((Boolean) response.path("$.data.unblockUser.isBlocked")).isFalse();
        assertThat(blocked(alice, bob)).isFalse();
        assertThat(follows(alice, bob)).as("follows are not restored").isFalse();
        assertThat(relationship(alice, bob)).isEqualTo("NONE");
        assertThat(relationship(bob, alice)).isEqualTo("NONE");
        assertThat((Integer) response.path("$.data.unblockUser.viewer.followingCount")).isZero();
    }

    @Test
    void unblockingNeverRevealsThatAnotherUserBlockedTheViewer_D064() {
        TestUser alice = createSignedInUser();
        TestUser bob = createSignedInUser();
        TestUser stranger = createSignedInUser();
        block(alice, bob);
        String unknownId = "3f2c1b9e-5d44-4c63-9f1a-0a1b2c3d4e5f";
        String document = "mutation { unblockUser(input: { userId: \"%s\" }) { userId isBlocked viewer { id } } }";

        // Alice blocked bob, so for bob alice does not exist: the answer is the one for an unknown id, byte for byte,
        // and nothing changes.
        GraphQlResponse byBob = graphql(document.formatted(alice.id()), token(bob));
        GraphQlResponse forUnknown = graphql(document.formatted(unknownId), token(bob));

        assertThat(byBob.errorCode()).isEqualTo("NOT_FOUND");
        assertThat(byBob.status()).isEqualTo(forUnknown.status());
        assertThat(byBob.body()).isEqualTo(forUnknown.body());
        assertThat(blocked(alice, bob)).isTrue();
        // Mutual blocks: bob blocked alice too, so his unblock is a real one and leaves alice's block.
        arrangeBlock(bob, alice);
        assertOk(unblock(bob, alice));
        assertThat(blocked(bob, alice)).isFalse();
        assertThat(blocked(alice, bob)).isTrue();
        // An existing user nobody blocked is a no-op success; an own block is removed.
        GraphQlResponse noBlock = unblock(bob, stranger);
        assertOk(noBlock);
        assertThat((Boolean) noBlock.path("$.data.unblockUser.isBlocked")).isFalse();
        assertOk(unblock(alice, bob));
        assertThat(blocked(alice, bob)).isFalse();
        assertThat(graphql(document.formatted(unknownId), token(alice)).errorCode()).isEqualTo("NOT_FOUND");
    }

    @Test
    void theBlockerGetsTheBlockedUsersAvatarButNotTheirCover_BR12_9() {
        TestUser alice = createSignedInUser();
        TestUser bob = createSignedInUser();
        String avatar = setAvatar(bob);
        UUID coverId = idOf(uploadJpeg(token(bob)));
        GraphQlResponse cover = graphql("""
                mutation($input: UpdateProfileInput!) { updateProfile(input: $input) { user { cover { url } } } }""",
                Map.of("input", Map.of("coverMediaId", coverId.toString())), token(bob));
        assertOk(cover);
        String coverUrl = cover.path("$.data.updateProfile.user.cover.url");
        assertThat(download(token(alice), coverUrl).status()).isEqualTo(200);

        block(alice, bob);

        assertThat(download(token(alice), avatar).status()).isEqualTo(200);
        assertThat(download(token(alice), coverUrl).status()).isEqualTo(404);
        assertThat(download(token(bob), coverUrl).status()).isEqualTo(200);
    }

    // ---- the blocked list ----------------------------------------------------------------------------

    @Test
    void theBlockedListShowsBasicIdentityNewestFirstAndPages_PRD15() {
        TestUser alice = createSignedInUser();
        List<TestUser> blockedUsers = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            TestUser other = createSignedInUser();
            blockedUsers.add(other);
            block(alice, other);
            clock.advance(Duration.ofSeconds(1));
        }
        String avatar = setAvatar(blockedUsers.get(2));

        GraphQlResponse first = blockedUsers(alice, 2, null);

        assertOk(first);
        List<String> ids = first.path("$.data.blockedUsers.edges[*].node.id");
        assertThat(ids).containsExactly(blockedUsers.get(2).id().toString(), blockedUsers.get(1).id().toString());
        assertThat((String) first.path("$.data.blockedUsers.edges[0].node.username"))
                .isEqualTo(username(blockedUsers.get(2)));
        assertThat((String) first.path("$.data.blockedUsers.edges[0].node.firstName")).isEqualTo("Test");
        assertThat((String) first.path("$.data.blockedUsers.edges[0].node.avatar.url")).isEqualTo(avatar);
        assertThat((String) first.path("$.data.blockedUsers.edges[0].node.blockedAt")).isNotNull();
        assertThat((Boolean) first.path("$.data.blockedUsers.pageInfo.hasNextPage")).isTrue();
        GraphQlResponse second = blockedUsers(alice, 2, first.path("$.data.blockedUsers.pageInfo.endCursor"));
        List<String> rest = second.path("$.data.blockedUsers.edges[*].node.id");
        assertThat(rest).containsExactly(blockedUsers.get(0).id().toString());
        assertThat((Boolean) second.path("$.data.blockedUsers.pageInfo.hasNextPage")).isFalse();
    }

    @Test
    void theBlockedListIsPrivateToTheBlockerAndHidesUsersWhoBlockedBack_BR12_9() {
        TestUser alice = createSignedInUser();
        TestUser bob = createSignedInUser();
        TestUser carol = createSignedInUser();
        block(alice, bob);
        arrangeBlock(carol, alice);
        arrangeBlock(bob, alice);

        List<String> aliceList = blockedUsers(alice, null, null).path("$.data.blockedUsers.edges[*].node.id");
        List<String> bobList = blockedUsers(bob, null, null).path("$.data.blockedUsers.edges[*].node.id");

        // Bob blocked alice too (a race); alice's list does not reveal that bob also blocked her... it simply omits him.
        assertThat(aliceList).isEmpty();
        assertThat(bobList).isEmpty();
        assertThat(blockedUsers(carol, null, null).<List<String>>path("$.data.blockedUsers.edges[*].node.id"))
                .containsExactly(alice.id().toString());
    }

    @Test
    void aBlockedUserFieldOfTheListHasNoProfileContent() {
        TestUser alice = createSignedInUser();

        GraphQlResponse response = graphql("{ blockedUsers { edges { node { bio } } } }", token(alice));

        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void aRepeatBlockWhenTheOtherUserBlockedBackAnswersLikeAPlainRepeat_BR12_9() {
        TestUser alice = createSignedInUser();
        TestUser bob = createSignedInUser();
        TestUser carol = createSignedInUser();
        block(alice, bob);
        block(alice, carol);
        arrangeBlock(bob, alice);

        GraphQlResponse mutual = block(alice, bob);
        GraphQlResponse plain = block(alice, carol);

        assertOk(mutual);
        assertOk(plain);
        assertThat((Boolean) mutual.path("$.data.blockUser.isBlocked")).isTrue();
        assertThat((Boolean) plain.path("$.data.blockUser.isBlocked")).isTrue();
        assertThat(count("SELECT count(*) FROM user_block WHERE blocker_id = ?", alice.id())).isEqualTo(2);
    }
}
