package com.gezgin.social;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Follow, request, accept, reject, cancel, unfollow, remove follower, the lists and the counters (BR-12.2 to BR-12.5,
 * PRD sections 13 and 14, API_CONTRACT section 10 "Social", D-064).
 */
class FollowIT extends SocialTestBase {

    private static final String ID = "3f2c1b9e-5d44-4c63-9f1a-0a1b2c3d4e5f";

    private void assertOk(GraphQlResponse response) {
        assertThat(response.value("$.errors")).as(response.body()).isNull();
    }

    private static String relationshipOf(GraphQlResponse response) {
        return response.path("$.data.%s.user.viewerRelationship".formatted(operationOf(response)));
    }

    private static String operationOf(GraphQlResponse response) {
        Map<String, Object> data = response.path("$.data");
        return data.keySet().iterator().next();
    }

    // ---- follow (BR-12.2) -------------------------------------------------------------------------

    @Test
    void followingAPublicAccountCreatesTheFollowAtOnceAndAnnouncesIt_BR12_2() {
        TestUser alice = createSignedInUser();
        TestUser bob = createSignedInUser();

        GraphQlResponse response = follow(alice, bob);

        assertOk(response);
        assertThat(relationshipOf(response)).isEqualTo("FOLLOWING");
        assertThat((Integer) response.path("$.data.follow.user.followersCount")).isEqualTo(1);
        assertThat((Integer) response.path("$.data.follow.viewer.followingCount")).isEqualTo(1);
        assertThat(follows(alice, bob)).isTrue();
        assertThat(events.follows).hasSize(1);
        assertThat(events.follows.get(0).followerId()).isEqualTo(alice.id());
        assertThat(events.follows.get(0).followeeId()).isEqualTo(bob.id());
        assertThat(events.requests).isEmpty();
        assertThat(events.accepted).isEmpty();
        assertCountersMatchTheFollows();
    }

    @Test
    void followingAPrivateAccountCreatesARequestAndNoFollow_BR12_2() {
        TestUser alice = createSignedInUser();
        TestUser bob = privateUser();

        GraphQlResponse response = follow(alice, bob);

        assertOk(response);
        assertThat(relationshipOf(response)).isEqualTo("REQUESTED");
        assertThat((Integer) response.path("$.data.follow.user.followersCount")).isZero();
        assertThat((Boolean) response.path("$.data.follow.user.isContentHidden")).isTrue();
        assertThat(follows(alice, bob)).isFalse();
        assertThat(requested(alice, bob)).isTrue();
        assertThat(events.requests).hasSize(1);
        assertThat(events.requests.get(0).requesterId()).isEqualTo(alice.id());
        assertThat(events.requests.get(0).targetId()).isEqualTo(bob.id());
        assertThat(events.follows).isEmpty();
        // The target sees who asked.
        GraphQlResponse asSeenByBob = user(bob, alice);
        assertThat((Boolean) asSeenByBob.path("$.data.user.hasRequestedViewer")).isTrue();
        assertThat((Boolean) asSeenByBob.path("$.data.user.followsViewer")).isFalse();
    }

    @Test
    void aDuplicateFollowOrRequestIsANoOpThatReturnsTheCurrentState_BR12_2() {
        TestUser alice = createSignedInUser();
        TestUser publicBob = createSignedInUser();
        TestUser privateCarol = privateUser();

        follow(alice, publicBob);
        GraphQlResponse again = follow(alice, publicBob);
        follow(alice, privateCarol);
        GraphQlResponse askedAgain = follow(alice, privateCarol);

        assertOk(again);
        assertThat(relationshipOf(again)).isEqualTo("FOLLOWING");
        assertThat(relationshipOf(askedAgain)).isEqualTo("REQUESTED");
        assertThat(count("SELECT count(*) FROM user_follow")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM follow_request")).isEqualTo(1);
        assertThat(followers(publicBob)).isEqualTo(1);
        assertThat(following(alice)).isEqualTo(1);
        assertThat(events.follows).hasSize(1);
        assertThat(events.requests).hasSize(1);
    }

    @Test
    void followingYourselfIsValidationFailedOnEveryOperation_BR12_2() {
        TestUser alice = createSignedInUser();

        for (String operation : List.of("follow", "unfollow", "removeFollower", "cancelFollowRequest",
                "acceptFollowRequest", "rejectFollowRequest", "blockUser", "unblockUser")) {
            GraphQlResponse response = graphql("mutation($input: %s) { %s(input: $input) { __typename } }".formatted(
                    Character.toUpperCase(operation.charAt(0)) + operation.substring(1) + "Input!", operation),
                    Map.of("input", Map.of("userId", alice.id().toString())), token(alice));
            assertThat(response.errorCode()).as(operation).isEqualTo("VALIDATION_FAILED");
            assertThat((String) response.path("$.errors[0].extensions.fields[0].field")).as(operation)
                    .isEqualTo("userId");
        }
        assertThat(count("SELECT count(*) FROM user_follow")).isZero();
    }

    @Test
    void anUnknownMalformedOrSuspendedUserIsNotFoundOrInvalid() {
        TestUser alice = createSignedInUser();
        TestUser suspended = createSignedInUser();
        suspend(suspended);

        GraphQlResponse unknown = graphql("""
                mutation { follow(input: { userId: "%s" }) { user { id } } }""".formatted(ID), token(alice));
        GraphQlResponse malformed = graphql("""
                mutation { follow(input: { userId: "not-a-uuid" }) { user { id } } }""", token(alice));

        assertThat(unknown.errorCode()).isEqualTo("NOT_FOUND");
        assertThat(malformed.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat((String) malformed.path("$.errors[0].extensions.fields[0].rule")).isEqualTo("Format");
        for (String operation : List.of("follow", "unfollow", "removeFollower", "cancelFollowRequest",
                "acceptFollowRequest", "rejectFollowRequest")) {
            assertThat(op(operation, alice, suspended).errorCode()).as(operation).isEqualTo("NOT_FOUND");
        }
        assertThat(block(alice, suspended).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(unblock(alice, suspended).errorCode()).isEqualTo("NOT_FOUND");
    }

    // ---- unfollow and remove follower (BR-12.4) -----------------------------------------------------

    @Test
    void unfollowDeletesTheFollowAndTheCountsFollow_BR12_4() {
        TestUser alice = createSignedInUser();
        TestUser bob = createSignedInUser();
        follow(alice, bob);

        GraphQlResponse response = unfollow(alice, bob);

        assertOk(response);
        assertThat(relationshipOf(response)).isEqualTo("NONE");
        assertThat((Integer) response.path("$.data.unfollow.user.followersCount")).isZero();
        assertThat((Integer) response.path("$.data.unfollow.viewer.followingCount")).isZero();
        assertThat(follows(alice, bob)).isFalse();
        assertCountersMatchTheFollows();
    }

    @Test
    void unfollowWithoutAFollowIsANoOpAndLeavesAPendingRequestAlone_BR12_4() {
        TestUser alice = createSignedInUser();
        TestUser bob = privateUser();
        follow(alice, bob);

        GraphQlResponse response = unfollow(alice, bob);

        assertOk(response);
        assertThat(relationshipOf(response)).isEqualTo("REQUESTED");
        assertThat(requested(alice, bob)).isTrue();
        assertOk(unfollow(alice, createSignedInUser()));
        assertCountersMatchTheFollows();
    }

    @Test
    void anOwnerCanRemoveAFollowerWithoutNotifyingOrBlockingThem_BR12_4() {
        TestUser alice = createSignedInUser();
        TestUser bob = createSignedInUser();
        follow(alice, bob);
        events.reset();

        GraphQlResponse removed = removeFollower(bob, alice);
        GraphQlResponse removedAgain = removeFollower(bob, alice);

        assertOk(removed);
        assertOk(removedAgain);
        assertThat(relationshipOf(removed)).isEqualTo("NONE");
        assertThat((Integer) removed.path("$.data.removeFollower.viewer.followersCount")).isZero();
        assertThat(follows(alice, bob)).isFalse();
        assertThat(blocked(bob, alice)).isFalse();
        assertThat(events.follows).isEmpty();
        assertThat(events.requests).isEmpty();
        assertThat(events.accepted).isEmpty();
        // The removed user may follow again.
        assertThat(relationshipOf(follow(alice, bob))).isEqualTo("FOLLOWING");
        assertCountersMatchTheFollows();
    }

    @Test
    void removeFollowerOnlyRemovesAFollowOfTheViewer_BR12_4() {
        TestUser alice = createSignedInUser();
        TestUser bob = createSignedInUser();
        follow(bob, alice);

        // Alice does not follow bob: removing "follower bob" of bob's followers is a no-op, bob still follows alice.
        GraphQlResponse response = removeFollower(bob, alice);

        assertOk(response);
        assertThat(follows(bob, alice)).isTrue();
        assertThat(follows(alice, bob)).isFalse();
    }

    // ---- requests (BR-12.3) -------------------------------------------------------------------------

    @Test
    void acceptingARequestCreatesTheFollowAndTellsTheRequester_BR12_3() {
        TestUser alice = createSignedInUser();
        TestUser bob = privateUser();
        follow(alice, bob);
        events.reset();

        GraphQlResponse response = accept(bob, alice);

        assertOk(response);
        // The payload is bob's view of alice and bob's own profile.
        assertThat(relationshipOf(response)).isEqualTo("NONE");
        assertThat((Boolean) response.path("$.data.acceptFollowRequest.user.followsViewer")).isTrue();
        assertThat((Boolean) response.path("$.data.acceptFollowRequest.user.hasRequestedViewer")).isFalse();
        assertThat((Integer) response.path("$.data.acceptFollowRequest.viewer.followersCount")).isEqualTo(1);
        assertThat(follows(alice, bob)).isTrue();
        assertThat(requested(alice, bob)).isFalse();
        assertThat(following(alice)).isEqualTo(1);
        assertThat(events.accepted).hasSize(1);
        assertThat(events.accepted.get(0).requesterId()).isEqualTo(alice.id());
        assertThat(events.accepted.get(0).targetId()).isEqualTo(bob.id());
        assertThat(events.follows).as("no NEW_FOLLOWER for an accepted request").isEmpty();
        assertThat(relationship(alice, bob)).isEqualTo("FOLLOWING");
        assertCountersMatchTheFollows();
    }

    @Test
    void acceptingAgainIsASuccessAndNothingToAcceptIsNotFound_D064() {
        TestUser alice = createSignedInUser();
        TestUser bob = privateUser();
        TestUser carol = createSignedInUser();
        follow(alice, bob);
        accept(bob, alice);
        events.reset();

        GraphQlResponse again = accept(bob, alice);
        GraphQlResponse nothing = accept(bob, carol);

        assertOk(again);
        assertThat(events.accepted).isEmpty();
        assertThat(followers(bob)).isEqualTo(1);
        assertThat(nothing.errorCode()).isEqualTo("NOT_FOUND");
        assertCountersMatchTheFollows();
    }

    @Test
    void rejectingDeletesTheRequestWithoutANotificationAndTheUserMayAskAgain_BR12_3() {
        TestUser alice = createSignedInUser();
        TestUser bob = privateUser();
        follow(alice, bob);
        events.reset();

        GraphQlResponse rejected = reject(bob, alice);
        GraphQlResponse rejectedAgain = reject(bob, alice);

        assertOk(rejected);
        assertOk(rejectedAgain);
        assertThat(requested(alice, bob)).isFalse();
        assertThat(follows(alice, bob)).isFalse();
        assertThat(events.accepted).isEmpty();
        assertThat(events.follows).isEmpty();
        assertThat(relationship(alice, bob)).isEqualTo("NONE");
        assertThat(relationshipOf(follow(alice, bob))).isEqualTo("REQUESTED");
    }

    @Test
    void rejectDoesNotRemoveAnExistingFollow_BR12_3() {
        TestUser alice = createSignedInUser();
        TestUser bob = privateUser();
        follow(alice, bob);
        accept(bob, alice);

        assertOk(reject(bob, alice));

        assertThat(follows(alice, bob)).isTrue();
    }

    @Test
    void theRequesterCanCancelAPendingRequest_BR12_3() {
        TestUser alice = createSignedInUser();
        TestUser bob = privateUser();
        follow(alice, bob);

        GraphQlResponse cancelled = cancel(alice, bob);
        GraphQlResponse cancelledAgain = cancel(alice, bob);

        assertOk(cancelled);
        assertOk(cancelledAgain);
        assertThat(relationshipOf(cancelled)).isEqualTo("NONE");
        assertThat(requested(alice, bob)).isFalse();
        assertThat(count("SELECT count(*) FROM follow_request")).isZero();
        assertThat(events.accepted).isEmpty();
    }

    @Test
    void cancelDoesNotRemoveAnApprovedFollow_BR12_3() {
        TestUser alice = createSignedInUser();
        TestUser bob = privateUser();
        follow(alice, bob);
        accept(bob, alice);

        GraphQlResponse response = cancel(alice, bob);

        assertOk(response);
        assertThat(relationshipOf(response)).isEqualTo("FOLLOWING");
        assertThat(follows(alice, bob)).isTrue();
    }

    @Test
    void aFollowAndARequestOfOnePairNeverCoexist_DATA_MODEL_4() {
        TestUser alice = createSignedInUser();
        TestUser bob = privateUser();
        follow(alice, bob);
        accept(bob, alice);

        // Even when the account is private, asking again while following is a no-op, not a second row.
        assertThat(relationshipOf(follow(alice, bob))).isEqualTo("FOLLOWING");

        assertThat(count("SELECT count(*) FROM follow_request")).isZero();
        assertThat(count("SELECT count(*) FROM user_follow")).isEqualTo(1);
    }

    @Test
    void theDatabaseRefusesSelfRowsAndDuplicates_BR22_2() {
        TestUser alice = createSignedInUser();
        TestUser bob = createSignedInUser();
        arrangeFollow(alice, bob);

        for (String sql : List.of(
                "INSERT INTO user_follow (follower_id, followee_id, created_at) VALUES (?, ?, now())",
                "INSERT INTO follow_request (requester_id, target_id, created_at) VALUES (?, ?, now())",
                "INSERT INTO user_block (blocker_id, blocked_id, created_at) VALUES (?, ?, now())")) {
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(sql, alice.id(), alice.id()))
                    .as("self row: " + sql).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        }
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO user_follow (follower_id, followee_id, created_at) VALUES (?, ?, now())",
                alice.id(), bob.id())).isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(
                "UPDATE user_stats SET follower_count = -1 WHERE user_id = ?", alice.id()))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    // ---- incoming requests ---------------------------------------------------------------------------

    @Test
    void incomingRequestsAreListedNewestFirstWithTheirCountAndPaged_D064() {
        TestUser bob = privateUser();
        List<TestUser> requesters = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            TestUser requester = createSignedInUser();
            requesters.add(requester);
            follow(requester, bob);
            clock.advance(Duration.ofSeconds(1));
        }
        String document = """
                query($first: Int, $after: String) { incomingFollowRequestCount
                  incomingFollowRequests(first: $first, after: $after) {
                    edges { cursor node { createdAt user { %s } } } pageInfo { hasNextPage endCursor } } }"""
                .formatted(USER_FIELDS);

        GraphQlResponse first = graphql(document, Map.of("first", 2), token(bob));

        assertOk(first);
        assertThat((Integer) first.path("$.data.incomingFollowRequestCount")).isEqualTo(5);
        List<String> ids = first.path("$.data.incomingFollowRequests.edges[*].node.user.id");
        assertThat(ids).containsExactly(requesters.get(4).id().toString(), requesters.get(3).id().toString());
        assertThat((Boolean) first.path("$.data.incomingFollowRequests.pageInfo.hasNextPage")).isTrue();
        assertThat((String) first.path("$.data.incomingFollowRequests.edges[0].node.user.viewerRelationship"))
                .isEqualTo("NONE");

        // A new request arrives between the pages: the next page neither repeats nor skips.
        TestUser late = createSignedInUser();
        follow(late, bob);
        GraphQlResponse second = graphql(document,
                Map.of("first", 10, "after", first.path("$.data.incomingFollowRequests.pageInfo.endCursor")),
                token(bob));

        List<String> rest = second.path("$.data.incomingFollowRequests.edges[*].node.user.id");
        assertThat(rest).containsExactly(requesters.get(2).id().toString(), requesters.get(1).id().toString(),
                requesters.get(0).id().toString());
        assertThat((Boolean) second.path("$.data.incomingFollowRequests.pageInfo.hasNextPage")).isFalse();
    }

    @Test
    void theRequestCountEqualsTheListWhenARequesterIsSuspended_D064() {
        TestUser bob = privateUser();
        TestUser alice = createSignedInUser();
        TestUser mallory = createSignedInUser();
        follow(alice, bob);
        follow(mallory, bob);
        suspend(mallory);

        GraphQlResponse response = graphql("""
                { incomingFollowRequestCount incomingFollowRequests { edges { node { user { id } } } } }""", token(bob));

        assertOk(response);
        List<String> ids = response.path("$.data.incomingFollowRequests.edges[*].node.user.id");
        assertThat(ids).containsExactly(alice.id().toString());
        assertThat((Integer) response.path("$.data.incomingFollowRequestCount")).isEqualTo(1);
    }

    @Test
    void aUserWithNoRequestsHasAnEmptyListAndCountZero() {
        TestUser bob = createSignedInUser();

        GraphQlResponse response = graphql("""
                { incomingFollowRequestCount incomingFollowRequests { edges { cursor } pageInfo { hasNextPage endCursor } } }""",
                token(bob));

        assertOk(response);
        assertThat((Integer) response.path("$.data.incomingFollowRequestCount")).isZero();
        assertThat((List<?>) response.path("$.data.incomingFollowRequests.edges")).isEmpty();
        assertThat((Boolean) response.path("$.data.incomingFollowRequests.pageInfo.hasNextPage")).isFalse();
        assertThat((String) response.path("$.data.incomingFollowRequests.pageInfo.endCursor")).isNull();
    }

    // ---- followers and following ---------------------------------------------------------------------

    @Test
    void followersAndFollowingAreListedNewestFollowFirstAndPagedStably_D064() {
        TestUser target = createSignedInUser();
        List<TestUser> followers = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            TestUser follower = createSignedInUser();
            followers.add(follower);
            follow(follower, target);
            clock.advance(Duration.ofSeconds(1));
        }
        TestUser viewer = createSignedInUser();

        GraphQlResponse first = people("followers", viewer, target, 2, null);

        assertOk(first);
        assertThat(userIds(first, "followers"))
                .containsExactly(followers.get(4).id().toString(), followers.get(3).id().toString());
        assertThat((Boolean) first.path("$.data.followers.pageInfo.hasNextPage")).isTrue();
        // Someone follows between the pages; and an earlier follower leaves: the cursor keeps its place.
        follow(createSignedInUser(), target);
        unfollow(followers.get(4), target);
        GraphQlResponse second = people("followers", viewer, target, 10,
                first.path("$.data.followers.pageInfo.endCursor"));

        assertThat(userIds(second, "followers")).containsExactly(followers.get(2).id().toString(),
                followers.get(1).id().toString(), followers.get(0).id().toString());
        assertThat((Boolean) second.path("$.data.followers.pageInfo.hasNextPage")).isFalse();
        // Every node carries the viewer-relative fields.
        assertThat((String) second.path("$.data.followers.edges[0].node.viewerRelationship")).isEqualTo("NONE");

        GraphQlResponse following = people("following", viewer, followers.get(0), null, null);
        assertThat(userIds(following, "following")).containsExactly(target.id().toString());
    }

    @Test
    void theListsOfAPrivateAccountAreEmptyForStrangersAndShownToFollowersAndTheOwner_BR12_7() {
        TestUser owner = privateUser();
        TestUser friend = createSignedInUser();
        TestUser stranger = createSignedInUser();
        TestUser requester = createSignedInUser();
        follow(friend, owner);
        accept(owner, friend);
        follow(requester, owner);
        follow(owner, friend);

        for (String field : List.of("followers", "following")) {
            GraphQlResponse asStranger = people(field, stranger, owner, null, null);
            assertOk(asStranger);
            assertThat(userIds(asStranger, field)).as(field + " for a stranger").isEmpty();
            assertThat((Boolean) asStranger.path("$.data.%s.pageInfo.hasNextPage".formatted(field))).isFalse();
            assertThat(userIds(people(field, requester, owner, null, null), field)).as(field + " for a requester")
                    .isEmpty();
            assertThat(userIds(people(field, friend, owner, null, null), field)).as(field + " for a follower")
                    .hasSize(1);
            assertThat(userIds(people(field, owner, owner, null, null), field)).as(field + " for the owner").hasSize(1);
        }
        // The profile says why.
        assertThat((Boolean) user(stranger, owner).path("$.data.user.isContentHidden")).isTrue();
    }

    @Test
    void listsValidateTheirArgumentsAndNeedAnExistingUser() {
        TestUser viewer = createSignedInUser();
        TestUser target = createSignedInUser();

        assertThat(people("followers", viewer, target, 0, null).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(people("following", viewer, target, 51, null).errorCode()).isEqualTo("VALIDATION_FAILED");
        GraphQlResponse badCursor = people("followers", viewer, target, 5, "not-a-cursor");
        assertThat(badCursor.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat((String) badCursor.path("$.errors[0].extensions.fields[0].field")).isEqualTo("after");
        assertThat(graphql("{ followers(userId: \"x\") { edges { cursor } } }", token(viewer)).errorCode())
                .isEqualTo("VALIDATION_FAILED");
        assertThat(graphql("{ following(userId: \"%s\") { edges { cursor } } }".formatted(ID), token(viewer))
                .errorCode()).isEqualTo("NOT_FOUND");
        assertThat(graphql("{ incomingFollowRequests(first: 99) { edges { cursor } } }", token(viewer)).errorCode())
                .isEqualTo("VALIDATION_FAILED");
        assertThat(graphql("{ blockedUsers(first: 0) { edges { cursor } } }", token(viewer)).errorCode())
                .isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void aSuspendedFollowerIsLeftOutOfTheListsButTheOtherUsersAreStillReturned_BR12_10() {
        TestUser target = createSignedInUser();
        TestUser alice = createSignedInUser();
        TestUser mallory = createSignedInUser();
        TestUser bob = createSignedInUser();
        follow(alice, target);
        clock.advance(Duration.ofSeconds(1));
        follow(mallory, target);
        clock.advance(Duration.ofSeconds(1));
        follow(bob, target);
        suspend(mallory);

        GraphQlResponse page = people("followers", createSignedInUser(), target, 2, null);

        // The suspended follower is filtered in the database: the page of two is still full and exact.
        assertThat(userIds(page, "followers")).containsExactly(bob.id().toString(), alice.id().toString());
        assertThat((Boolean) page.path("$.data.followers.pageInfo.hasNextPage")).isFalse();
    }

    @Test
    void theViewerRelationshipOfAUserIsFollowingRequestedOrNone_BR12_1() {
        TestUser alice = createSignedInUser();
        TestUser publicBob = createSignedInUser();
        TestUser privateCarol = privateUser();
        TestUser privateDave = privateUser();

        follow(alice, publicBob);
        follow(alice, privateCarol);
        follow(alice, privateDave);
        accept(privateDave, alice);

        assertThat(relationship(alice, publicBob)).isEqualTo("FOLLOWING");
        assertThat(relationship(alice, privateCarol)).isEqualTo("REQUESTED");
        assertThat(relationship(alice, privateDave)).isEqualTo("FOLLOWING");
        assertThat(relationship(publicBob, alice)).isEqualTo("NONE");
        assertThat(relationship(alice, alice)).isEqualTo("SELF");
        assertThat((Boolean) user(publicBob, alice).path("$.data.user.followsViewer")).isTrue();
        assertThat((Boolean) user(alice, alice).path("$.data.user.followsViewer")).isFalse();
    }

    @Test
    void everyOperationIsAuthenticated() {
        for (String operation : List.of("follow", "unfollow", "removeFollower", "cancelFollowRequest",
                "acceptFollowRequest", "rejectFollowRequest", "blockUser", "unblockUser")) {
            GraphQlResponse response = graphql("mutation { %s(input: { userId: \"%s\" }) { __typename } }"
                    .formatted(operation, ID));
            assertThat(response.errorCode()).as(operation).isEqualTo("UNAUTHENTICATED");
        }
    }
}
