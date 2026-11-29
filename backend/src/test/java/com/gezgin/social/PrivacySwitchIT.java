package com.gezgin.social;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** Switching an account between private and public (BR-12.6, PRV-1). */
class PrivacySwitchIT extends SocialTestBase {

    private void assertOk(GraphQlResponse response) {
        assertThat(response.value("$.errors")).as(response.body()).isNull();
    }

    @Test
    void goingPublicAcceptsEveryPendingRequestInTheSameOperation_BR12_6() {
        TestUser owner = privateUser();
        List<TestUser> requesters = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            TestUser requester = createSignedInUser();
            requesters.add(requester);
            follow(requester, owner);
        }
        TestUser alreadyFollowing = createSignedInUser();
        follow(alreadyFollowing, owner);
        accept(owner, alreadyFollowing);
        events.reset();
        assertThat(graphql("{ incomingFollowRequestCount }", token(owner)).<Integer>path("$.data.incomingFollowRequestCount"))
                .isEqualTo(4);

        GraphQlResponse response = setPrivacy(owner, false);

        assertOk(response);
        assertThat((Boolean) response.path("$.data.setProfilePrivacy.user.isPrivate")).isFalse();
        assertThat(count("SELECT count(*) FROM follow_request WHERE target_id = ?", owner.id())).isZero();
        for (TestUser requester : requesters) {
            assertThat(follows(requester, owner)).isTrue();
            assertThat(relationship(requester, owner)).isEqualTo("FOLLOWING");
            assertThat(following(requester)).isEqualTo(1);
        }
        assertThat(followers(owner)).isEqualTo(5);
        assertThat(graphql("{ incomingFollowRequestCount }", token(owner)).<Integer>path("$.data.incomingFollowRequestCount"))
                .isZero();
        // Each requester is told the follow exists; the owner gets no NEW_FOLLOWER for them (BR-12.3 and BR-12.2).
        assertThat(events.accepted).hasSize(4);
        assertThat(events.accepted.stream().map(FollowRequestAccepted::requesterId).toList())
                .containsExactlyInAnyOrderElementsOf(requesters.stream().map(TestUser::id).toList());
        assertThat(events.accepted).allMatch(event -> event.targetId().equals(owner.id()));
        assertThat(events.follows).isEmpty();
        assertThat(events.requests).isEmpty();
        assertCountersMatchTheFollows();
    }

    @Test
    void goingPublicWithNoRequestsOrWhenAlreadyPublicChangesNothingElse_BR12_6() {
        TestUser owner = createSignedInUser();
        TestUser alice = createSignedInUser();
        follow(alice, owner);
        events.reset();

        assertOk(setPrivacy(owner, false));

        assertThat(follows(alice, owner)).isTrue();
        assertThat(events.accepted).isEmpty();
        assertCountersMatchTheFollows();
    }

    @Test
    void goingPrivateKeepsTheExistingFollowersAndAsksNewOnesToRequest_BR12_6() {
        TestUser owner = createSignedInUser();
        TestUser follower = createSignedInUser();
        TestUser stranger = createSignedInUser();
        follow(follower, owner);

        GraphQlResponse response = setPrivacy(owner, true);

        assertOk(response);
        assertThat((Boolean) response.path("$.data.setProfilePrivacy.user.isPrivate")).isTrue();
        assertThat(follows(follower, owner)).isTrue();
        assertThat(followers(owner)).isEqualTo(1);
        assertThat(relationship(follower, owner)).isEqualTo("FOLLOWING");
        assertThat((Boolean) user(follower, owner).path("$.data.user.isContentHidden")).isFalse();
        assertThat((Boolean) user(stranger, owner).path("$.data.user.isContentHidden")).isTrue();
        assertThat(userIds(people("followers", follower, owner, null, null), "followers"))
                .containsExactly(follower.id().toString());
        assertThat(userIds(people("followers", stranger, owner, null, null), "followers")).isEmpty();
        // A new follow now needs the owner's approval.
        GraphQlResponse asked = follow(stranger, owner);
        assertThat((String) asked.path("$.data.follow.user.viewerRelationship")).isEqualTo("REQUESTED");
    }

    @Test
    void contentFollowsThePrivacySwitchImmediately_PRV_4() {
        TestUser owner = createSignedInUser();
        TestUser stranger = createSignedInUser();
        UUID place = place();
        Posted post = checkInWithPhoto(owner, place);
        assertThat(graphql("{ checkIn(id: \"%s\") { id } }".formatted(post.checkInId()), token(stranger))
                .value("$.errors")).isNull();
        assertThat(download(token(stranger), post.photoUrl()).status()).isEqualTo(200);

        setPrivacy(owner, true);

        assertThat(graphql("{ checkIn(id: \"%s\") { id } }".formatted(post.checkInId()), token(stranger)).errorCode())
                .isEqualTo("NOT_FOUND");
        assertThat(download(token(stranger), post.photoUrl()).status()).isEqualTo(404);
        assertThat(graphql("{ placeCheckIns(placeId: \"%s\") { edges { node { id } } } }".formatted(place),
                token(stranger)).<List<String>>path("$.data.placeCheckIns.edges[*].node.id")).isEmpty();

        setPrivacy(owner, false);

        assertThat(graphql("{ checkIn(id: \"%s\") { id } }".formatted(post.checkInId()), token(stranger)).value("$.errors"))
                .isNull();
        assertThat(download(token(stranger), post.photoUrl()).status()).isEqualTo(200);
    }

    @Test
    void anAccountThatBecamePublicNeverLeavesAPendingRequestBehind_BR12_6() {
        TestUser owner = privateUser();
        TestUser alice = createSignedInUser();
        follow(alice, owner);
        setPrivacy(owner, false);

        // After the switch the same call is a plain follow of a public account, and a repeat is a no-op.
        GraphQlResponse again = follow(alice, owner);

        assertOk(again);
        assertThat((String) again.path("$.data.follow.user.viewerRelationship")).isEqualTo("FOLLOWING");
        assertThat(count("SELECT count(*) FROM follow_request")).isZero();
        assertThat(Map.of("n", followers(owner))).containsEntry("n", 1);
    }

    @Autowired
    TransactionTemplate transaction;

    @Test
    void aRequestThatAppearsWhileTheSwitchWaitsForTheOwnersRowIsStillAccepted_BR12_6() throws Exception {
        TestUser owner = createSignedInUser();
        TestUser requester = createSignedInUser();
        // The test holds the owner's row, as a pair operation would; the switch reads "no requests", then waits for the row.
        CompletableFuture<GraphQlResponse> switching = new CompletableFuture<>();
        transaction.executeWithoutResult(status -> {
            jdbc.queryForList("SELECT id FROM user_account WHERE id = ? FOR UPDATE", owner.id());
            CompletableFuture.runAsync(() -> switching.complete(setPrivacy(owner, false)));
            waitUntilALockWaitExists();
            // The request is committed (with the owner's row lock released) after the switch has read the requests.
            arrangeRequest(requester, owner);
            jdbc.update("UPDATE user_profile SET is_private = true WHERE user_id = ?", owner.id());
        });

        GraphQlResponse response = switching.get(60, TimeUnit.SECONDS);

        assertOk(response);
        assertThat(count("SELECT count(*) FROM follow_request")).isZero();
        assertThat(follows(requester, owner)).isTrue();
        assertThat(followers(owner)).isEqualTo(1);
        assertThat(events.accepted).hasSize(1);
        assertCountersMatchTheFollows();
    }

    /** Polls until some backend waits for a lock: the switch has read the requests and is queued behind the test. */
    private void waitUntilALockWaitExists() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < deadline) {
            if (count("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'") > 0) {
                return;
            }
            Thread.onSpinWait();
        }
        throw new AssertionError("the switch never waited for the owner's row");
    }
}
