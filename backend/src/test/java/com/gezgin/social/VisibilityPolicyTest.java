package com.gezgin.social;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.social.VisibilityPolicy.Edge;
import com.gezgin.social.VisibilityPolicy.TargetFacts;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The decision table of the single visibility policy (BR-12.7, BR-12.8). Phase 2 can only produce SELF and NONE
 * rows through the database; the follow and block rows are tested here already so Phase 4 changes only the lookups.
 */
class VisibilityPolicyTest {

    private static final UUID VIEWER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID TARGET = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final TargetFacts PUBLIC = new TargetFacts(false, false, false);
    private static final TargetFacts PRIVATE = new TargetFacts(false, false, true);

    private static Visibility decide(UUID viewer, TargetFacts facts, Edge edge, boolean blocked) {
        return VisibilityPolicy.decide(viewer, TARGET, facts, edge, blocked).orElseThrow();
    }

    @Test
    void selfSeesEverythingOfAPublicAndAPrivateAccount_BR12_7() {
        for (TargetFacts facts : new TargetFacts[] {PUBLIC, PRIVATE}) {
            Visibility visibility = decide(TARGET, facts, Edge.NONE, false);
            assertThat(visibility.relationship()).isEqualTo(ViewerRelationship.SELF);
            assertThat(visibility.contentHidden()).isFalse();
            assertThat(visibility.canSeeContent()).isTrue();
        }
    }

    @Test
    void noRelationshipSeesAPublicAccountsContent_BR12_7() {
        Visibility visibility = decide(VIEWER, PUBLIC, Edge.NONE, false);

        assertThat(visibility.relationship()).isEqualTo(ViewerRelationship.NONE);
        assertThat(visibility.contentHidden()).isFalse();
    }

    @Test
    void noRelationshipDoesNotSeeAPrivateAccountsContent_BR12_7() {
        Visibility visibility = decide(VIEWER, PRIVATE, Edge.NONE, false);

        assertThat(visibility.relationship()).isEqualTo(ViewerRelationship.NONE);
        assertThat(visibility.contentHidden()).isTrue();
        assertThat(visibility.canSeeContent()).isFalse();
    }

    @Test
    void aPendingRequestDoesNotUnlockAPrivateAccountButNeverHidesAPublicOne_BR12_7() {
        assertThat(decide(VIEWER, PRIVATE, Edge.REQUESTED, false).contentHidden()).isTrue();
        assertThat(decide(VIEWER, PRIVATE, Edge.REQUESTED, false).relationship()).isEqualTo(ViewerRelationship.REQUESTED);
        assertThat(decide(VIEWER, PUBLIC, Edge.REQUESTED, false).contentHidden()).isFalse();
    }

    @Test
    void anApprovedFollowerSeesAPrivateAccountsContent_BR12_7() {
        Visibility visibility = decide(VIEWER, PRIVATE, Edge.FOLLOWING, false);

        assertThat(visibility.relationship()).isEqualTo(ViewerRelationship.FOLLOWING);
        assertThat(visibility.contentHidden()).isFalse();
    }

    @Test
    void aSuspendedOrUnverifiedTargetDoesNotExistForAnyone_BR12_10() {
        TargetFacts suspended = new TargetFacts(true, false, false);
        TargetFacts unverified = new TargetFacts(false, true, false);

        for (TargetFacts facts : new TargetFacts[] {suspended, unverified}) {
            for (Edge edge : Edge.values()) {
                assertThat(VisibilityPolicy.decide(VIEWER, TARGET, facts, edge, false)).isEmpty();
            }
            // Not even the account itself is shown as a profile.
            assertThat(VisibilityPolicy.decide(TARGET, TARGET, facts, Edge.NONE, false)).isEmpty();
        }
    }

    @Test
    void aBlockInEitherDirectionMakesTheTargetNotFoundWhateverTheEdge_BR12_9() {
        for (TargetFacts facts : new TargetFacts[] {PUBLIC, PRIVATE}) {
            for (Edge edge : Edge.values()) {
                Optional<Visibility> decision = VisibilityPolicy.decide(VIEWER, TARGET, facts, edge, true);
                assertThat(decision).as("%s %s", facts, edge).isEmpty();
            }
        }
    }

    @Test
    void theVisibilityCarriesTheTargetId_BR12_8() {
        assertThat(decide(VIEWER, PUBLIC, Edge.NONE, false).targetId()).isEqualTo(TARGET);
    }

    @Test
    void theReverseEdgeIsCarriedForEveryRelationshipExceptSelf_BR12_1() {
        VisibilityPolicy.Reverse follows = new VisibilityPolicy.Reverse(true, false);
        VisibilityPolicy.Reverse requested = new VisibilityPolicy.Reverse(false, true);

        for (Edge edge : Edge.values()) {
            Visibility followed = VisibilityPolicy.decide(VIEWER, TARGET, PUBLIC, edge, follows, false).orElseThrow();
            Visibility asked = VisibilityPolicy.decide(VIEWER, TARGET, PRIVATE, edge, requested, false).orElseThrow();
            assertThat(followed.followsViewer()).as("%s", edge).isTrue();
            assertThat(followed.hasRequestedViewer()).isFalse();
            assertThat(asked.hasRequestedViewer()).as("%s", edge).isTrue();
            assertThat(asked.followsViewer()).isFalse();
        }
        Visibility self = VisibilityPolicy.decide(TARGET, TARGET, PRIVATE, Edge.NONE, follows, false).orElseThrow();
        assertThat(self.followsViewer()).isFalse();
        assertThat(self.hasRequestedViewer()).isFalse();
    }

    @Test
    void thePrivacyFlagIsPartOfEveryDecision_BR12_2() {
        assertThat(decide(VIEWER, PRIVATE, Edge.FOLLOWING, false).targetPrivate()).isTrue();
        assertThat(decide(VIEWER, PUBLIC, Edge.NONE, false).targetPrivate()).isFalse();
        assertThat(decide(TARGET, PRIVATE, Edge.NONE, false).targetPrivate()).isTrue();
    }

    @Test
    void theBlockStateTellsWhoBlockedWhom() {
        assertThat(VisibilityPolicy.BlockState.BLOCKED_BY_VIEWER.blockedByViewer()).isTrue();
        assertThat(VisibilityPolicy.BlockState.BLOCKED_BY_VIEWER.blocksViewer()).isFalse();
        assertThat(VisibilityPolicy.BlockState.BLOCKS_VIEWER.blocksViewer()).isTrue();
        assertThat(VisibilityPolicy.BlockState.BOTH.blocksViewer()).isTrue();
        assertThat(VisibilityPolicy.BlockState.BOTH.blockedByViewer()).isTrue();
        assertThat(VisibilityPolicy.BlockState.NONE.blocksViewer()).isFalse();
    }
}
