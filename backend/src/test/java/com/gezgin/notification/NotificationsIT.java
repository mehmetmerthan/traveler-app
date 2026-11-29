package com.gezgin.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.gamification.ChallengeInstanceService;
import com.gezgin.notification.NotificationDirectory.NewNotification;
import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** Creation, listing, reading and marking of notifications (BR-14.2, BR-15, D-064, P4-04). */
class NotificationsIT extends NotificationTestBase {

    @Autowired
    private NotificationDirectory directory;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private ChallengeInstanceService challengeInstances;

    private static List<String> strings(GraphQlResponse response, String path) {
        List<String> values = response.path(path);
        return values;
    }

    // ---- triggers ---------------------------------------------------------------------------

    @Test
    void aFollowOfAPublicAccountNotifiesTheFollowee_BR15_1() {
        TestUser follower = createSignedInUser();
        TestUser followee = createSignedInUser();

        assertThat(follow(follower, followee).value("$.errors")).isNull();

        GraphQlResponse response = list(followee, null, null);
        assertThat((List<?>) response.path("$.data.notifications.edges")).hasSize(1);
        assertThat((String) response.path("$.data.notifications.edges[0].node.type")).isEqualTo("NEW_FOLLOWER");
        assertThat((String) response.path("$.data.notifications.edges[0].node.target")).isEqualTo("USER");
        assertThat((String) response.path("$.data.notifications.edges[0].node.actor.id")).isEqualTo(follower.id().toString());
        assertThat(response.value("$.data.notifications.edges[0].node.checkIn")).isNull();
        assertThat(response.value("$.data.notifications.edges[0].node.readAt")).isNull();
        assertThat((Boolean) response.path("$.data.notifications.edges[0].node.isRead")).isFalse();
        assertThat(unread(followee)).isEqualTo(1);
        assertThat(unread(follower)).isZero();
    }

    @Test
    void aFollowRequestAndItsAcceptanceNotifyTheRightUsers_BR15_1() {
        TestUser requester = createSignedInUser();
        TestUser target = createSignedInUser();
        makePrivate(target);

        follow(requester, target);
        assertThat(listedTypes(target)).containsExactly("FOLLOW_REQUEST");
        assertThat(listedTypes(requester)).isEmpty();

        clock.advance(Duration.ofSeconds(1));
        accept(target, requester);

        assertThat(listedTypes(requester)).containsExactly("FOLLOW_REQUEST_ACCEPTED");
        GraphQlResponse accepted = list(requester, null, null);
        assertThat((String) accepted.path("$.data.notifications.edges[0].node.actor.id")).isEqualTo(target.id().toString());
        // The target gets no NEW_FOLLOWER for an accepted request (BR-12.2).
        assertThat(listedTypes(target)).containsExactly("FOLLOW_REQUEST");
    }

    @Test
    void aLikeAndACommentNotifyTheOwnerWithTheirReferences_BR14_2_BR14_6() {
        TestUser owner = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID checkIn = checkIn(owner);

        like(other, checkIn);
        clock.advance(Duration.ofSeconds(1));
        GraphQlResponse commented = comment(other, checkIn, "Lovely place");
        String commentId = commented.path("$.data.addComment.comment.id");

        GraphQlResponse response = list(owner, null, null);
        assertThat(strings(response, "$.data.notifications.edges[*].node.type"))
                .containsExactly("CHECKIN_COMMENTED", "CHECKIN_LIKED");
        assertThat((String) response.path("$.data.notifications.edges[0].node.target")).isEqualTo("CHECKIN");
        assertThat((String) response.path("$.data.notifications.edges[0].node.checkIn.id")).isEqualTo(checkIn.toString());
        assertThat((String) response.path("$.data.notifications.edges[0].node.comment.id")).isEqualTo(commentId);
        assertThat((String) response.path("$.data.notifications.edges[0].node.comment.body")).isEqualTo("Lovely place");
        assertThat((String) response.path("$.data.notifications.edges[0].node.actor.id")).isEqualTo(other.id().toString());
        assertThat(response.value("$.data.notifications.edges[1].node.comment")).isNull();
    }

    @Test
    void theOwnersOwnLikesAndCommentsNeverNotify_BR15_2() {
        TestUser owner = createSignedInUser();
        UUID checkIn = checkIn(owner);

        like(owner, checkIn);
        comment(owner, checkIn, "my own note");

        assertThat(count("SELECT count(*) FROM notification")).isZero();
        assertThat(unread(owner)).isZero();
    }

    @Test
    void theDirectoryNeverCreatesANotificationForTheActorHimself_BR15_2() {
        TestUser user = createSignedInUser();
        TestUser other = createSignedInUser();

        Boolean self = transaction.execute(status ->
                directory.create(NewNotification.aboutUser(user.id(), NotificationType.NEW_FOLLOWER, user.id())).isPresent());
        Boolean foreign = transaction.execute(status ->
                directory.create(NewNotification.aboutUser(user.id(), NotificationType.NEW_FOLLOWER, other.id())).isPresent());

        assertThat(self).isFalse();
        assertThat(foreign).isTrue();
        assertThat(count("SELECT count(*) FROM notification")).isEqualTo(1);
    }

    @Test
    void thePhaseFiveTypesCanBeCreatedAndListedWithTheirReferences_BR15_1() {
        TestUser user = createSignedInUser();
        UUID badge = jdbc.queryForObject("SELECT id FROM badge WHERE code = 'ACH_FIRST_STEP'", UUID.class);
        // P5-04: notification.challenge_id references the challenge table, so the notification names a real instance.
        challengeInstances.ensureInstances();
        UUID challenge = jdbc.queryForObject("SELECT id FROM challenge ORDER BY id LIMIT 1", UUID.class);

        transaction.executeWithoutResult(status -> {
            directory.create(new NewNotification(user.id(), NotificationType.BADGE_EARNED, null, null, null, badge, null, null));
            directory.create(new NewNotification(user.id(), NotificationType.CHALLENGE_COMPLETED, null, null, null, null,
                    challenge, null));
            directory.create(new NewNotification(user.id(), NotificationType.MONTHLY_CHAMPION, null, null, null, null, null,
                    "2026-10"));
        });

        GraphQlResponse response = list(user, null, null);
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat(strings(response, "$.data.notifications.edges[*].node.target"))
                .containsExactlyInAnyOrder("BADGE", "CHALLENGE", "LEADERBOARD");
        assertThat(strings(response, "$.data.notifications.edges[*].node.month"))
                .containsExactlyInAnyOrder(null, null, "2026-10");
        assertThat(unread(user)).isEqualTo(3);
    }

    @Test
    void referencesThatDoNotFitTheTypeAreRejected() {
        TestUser user = createSignedInUser();

        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> transaction.executeWithoutResult(
                status -> directory.create(new NewNotification(user.id(), NotificationType.CHECKIN_LIKED, null, null, null,
                        null, null, null))));
    }

    @Test
    void aRepeatedFollowLoopDoesNotFloodWhileTheFirstNotificationIsUnread() {
        TestUser follower = createSignedInUser();
        TestUser followee = createSignedInUser();

        follow(follower, followee);
        unfollow(follower, followee);
        clock.advance(Duration.ofSeconds(1));
        follow(follower, followee);

        assertThat(listedTypes(followee)).containsExactly("NEW_FOLLOWER");
    }

    // ---- BR-14.2 ------------------------------------------------------------------------------

    @Test
    void unlikingRemovesTheUnreadNotificationAndAReLikeWithin24HoursDoesNotNotifyAgain_BR14_2() {
        TestUser owner = createSignedInUser();
        TestUser liker = createSignedInUser();
        UUID checkIn = checkIn(owner);

        like(liker, checkIn);
        assertThat(unread(owner)).isEqualTo(1);
        unlike(liker, checkIn);
        assertThat(listedIds(owner)).isEmpty();
        assertThat(unread(owner)).isZero();

        clock.advance(Duration.ofHours(23));
        like(liker, checkIn);
        assertThat(listedIds(owner)).as("re-like within 24 hours").isEmpty();
    }

    @Test
    void aReLikeAfter24HoursNotifiesAgain_BR14_2() {
        TestUser owner = createSignedInUser();
        TestUser liker = createSignedInUser();
        UUID checkIn = checkIn(owner);

        like(liker, checkIn);
        unlike(liker, checkIn);
        clock.advance(Duration.ofHours(24).plusMinutes(1));
        like(liker, checkIn);

        assertThat(listedTypes(owner)).containsExactly("CHECKIN_LIKED");
    }

    @Test
    void aReadLikeNotificationSurvivesAnUnlikeAndDoesNotRepeat_BR14_2() {
        TestUser owner = createSignedInUser();
        TestUser liker = createSignedInUser();
        UUID checkIn = checkIn(owner);
        like(liker, checkIn);
        String id = listedIds(owner).get(0);
        markRead(owner, id);

        unlike(liker, checkIn);
        clock.advance(Duration.ofMinutes(5));
        like(liker, checkIn);

        assertThat(listedIds(owner)).containsExactly(id);
        assertThat(unread(owner)).isZero();
    }

    @Test
    void repeatedLikesOfOneUserNotifyOnce_BR14_1() {
        TestUser owner = createSignedInUser();
        TestUser liker = createSignedInUser();
        UUID checkIn = checkIn(owner);

        like(liker, checkIn);
        like(liker, checkIn);

        assertThat(listedTypes(owner)).containsExactly("CHECKIN_LIKED");
    }

    // ---- hiding (BR-15.7, D-064) -------------------------------------------------------------

    @Test
    void notificationsOfABlockedActorAreHiddenAndNotCountedEitherWay_BR15_7() {
        TestUser owner = createSignedInUser();
        TestUser fan = createSignedInUser();
        TestUser stranger = createSignedInUser();
        follow(fan, owner);
        clock.advance(Duration.ofSeconds(1));
        follow(stranger, owner);
        String fanNotification = listedIds(owner).get(1);
        assertThat(unread(owner)).isEqualTo(2);

        arrangeBlock(owner, fan);

        assertThat(unread(owner)).isEqualTo(1);
        assertThat(listedIds(owner)).hasSize(1).doesNotContain(fanNotification);
        assertThat(one(owner, fanNotification).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(markRead(owner, fanNotification).errorCode()).isEqualTo("NOT_FOUND");

        // The other direction: the stranger blocks the owner.
        jdbc.update("DELETE FROM user_block");
        assertThat(unread(owner)).isEqualTo(2);
        arrangeBlock(stranger, owner);
        assertThat(unread(owner)).isEqualTo(1);
        assertThat(listedIds(owner)).hasSize(1);

        // Unblocking brings them back: nothing was deleted.
        jdbc.update("DELETE FROM user_block");
        assertThat(listedIds(owner)).hasSize(2);
        assertThat(unread(owner)).isEqualTo(2);
    }

    @Test
    void notificationsOfASuspendedActorAreHidden_BR15_7() {
        TestUser owner = createSignedInUser();
        TestUser actor = createSignedInUser();
        follow(actor, owner);

        suspend(actor);

        assertThat(listedIds(owner)).isEmpty();
        assertThat(unread(owner)).isZero();
    }

    @Test
    void notificationsOfADeletedCheckInAreHiddenAndNotCounted_D69() {
        TestUser owner = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID doomed = checkIn(owner);
        UUID kept = checkIn(owner);
        like(other, doomed);
        clock.advance(Duration.ofSeconds(1));
        comment(other, doomed, "on the doomed one");
        clock.advance(Duration.ofSeconds(1));
        like(other, kept);
        String doomedNotification = listedIds(owner).get(2);
        assertThat(unread(owner)).isEqualTo(3);

        deleteCheckIn(owner, doomed);

        assertThat(listedTypes(owner)).containsExactly("CHECKIN_LIKED");
        assertThat(unread(owner)).isEqualTo(1);
        assertThat(one(owner, doomedNotification).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(markRead(owner, doomedNotification).errorCode()).isEqualTo("NOT_FOUND");
    }

    @Test
    void notificationsOfADeletedCommentAreHiddenAndNotCounted_D69() {
        TestUser owner = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID checkIn = checkIn(owner);
        String commentId = comment(other, checkIn, "to be deleted").path("$.data.addComment.comment.id");
        assertThat(unread(owner)).isEqualTo(1);

        assertThat(deleteComment(other, commentId).value("$.errors")).isNull();

        assertThat(listedIds(owner)).isEmpty();
        assertThat(unread(owner)).isZero();
    }

    @Test
    void theUnreadCountEqualsTheUnreadNotificationsOfTheList_D64() {
        TestUser owner = createSignedInUser();
        TestUser a = createSignedInUser();
        TestUser b = createSignedInUser();
        TestUser c = createSignedInUser();
        UUID checkIn = checkIn(owner);
        follow(a, owner);
        clock.advance(Duration.ofSeconds(1));
        like(b, checkIn);
        clock.advance(Duration.ofSeconds(1));
        comment(c, checkIn, "hello");
        clock.advance(Duration.ofSeconds(1));
        follow(c, owner);
        markRead(owner, listedIds(owner).get(1));
        arrangeBlock(owner, a);

        GraphQlResponse response = list(owner, 50, null);
        List<Boolean> reads = response.path("$.data.notifications.edges[*].node.isRead");
        long unreadInList = reads.stream().filter(read -> !read).count();

        assertThat(unread(owner)).isEqualTo((int) unreadInList).isEqualTo(2);
    }

    // ---- reading and marking ------------------------------------------------------------------

    @Test
    void markingOneReadIsIdempotentAndKeepsTheFirstReadAt_BR15_4() {
        TestUser owner = createSignedInUser();
        follow(createSignedInUser(), owner);
        follow(createSignedInUser(), owner);
        String id = listedIds(owner).get(0);

        GraphQlResponse first = markRead(owner, id);
        String readAt = first.path("$.data.markNotificationRead.notification.readAt");
        clock.advance(Duration.ofHours(1));
        GraphQlResponse second = markRead(owner, id);

        assertThat((Boolean) first.path("$.data.markNotificationRead.notification.isRead")).isTrue();
        assertThat((Integer) first.path("$.data.markNotificationRead.unreadCount")).isEqualTo(1);
        assertThat((String) second.path("$.data.markNotificationRead.notification.readAt")).isEqualTo(readAt);
        assertThat((Integer) second.path("$.data.markNotificationRead.unreadCount")).isEqualTo(1);
        assertThat(unread(owner)).isEqualTo(1);
    }

    @Test
    void anotherUsersNotificationAndAnUnknownIdAreNotFound() {
        TestUser owner = createSignedInUser();
        TestUser intruder = createSignedInUser();
        follow(createSignedInUser(), owner);
        String id = listedIds(owner).get(0);

        assertThat(one(intruder, id).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(markRead(intruder, id).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(one(owner, UUID.randomUUID().toString()).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(markRead(owner, UUID.randomUUID().toString()).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(count("SELECT count(*) FROM notification WHERE read_at IS NOT NULL")).isZero();
    }

    @Test
    void aSingleNotificationCanBeReadById() {
        TestUser owner = createSignedInUser();
        TestUser actor = createSignedInUser();
        follow(actor, owner);
        String id = listedIds(owner).get(0);

        GraphQlResponse response = one(owner, id);

        assertThat((String) response.path("$.data.notification.id")).isEqualTo(id);
        assertThat((String) response.path("$.data.notification.actor.id")).isEqualTo(actor.id().toString());
    }

    @Test
    void markAllReadIsIdempotentAndLeavesZeroUnread_BR15_4() {
        TestUser owner = createSignedInUser();
        follow(createSignedInUser(), owner);
        follow(createSignedInUser(), owner);
        follow(createSignedInUser(), owner);

        GraphQlResponse first = markAll(owner);
        GraphQlResponse second = markAll(owner);

        assertThat((Integer) first.path("$.data.markAllNotificationsRead.unreadCount")).isZero();
        assertThat((Integer) second.path("$.data.markAllNotificationsRead.unreadCount")).isZero();
        assertThat(unread(owner)).isZero();
        assertThat(listedIds(owner)).hasSize(3);
    }

    @Test
    void markAllReadOnlyTouchesTheCallersNotifications() {
        TestUser owner = createSignedInUser();
        TestUser other = createSignedInUser();
        follow(createSignedInUser(), owner);
        follow(createSignedInUser(), other);

        markAll(owner);

        assertThat(unread(other)).isEqualTo(1);
    }

    @Test
    void theListPagesNewestFirstWithoutGapsOrRepeats() {
        TestUser owner = createSignedInUser();
        List<String> actors = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            TestUser actor = createSignedInUser();
            actors.add(actor.id().toString());
            follow(actor, owner);
            clock.advance(Duration.ofSeconds(1));
        }

        GraphQlResponse first = list(owner, 2, null);
        String cursor = first.path("$.data.notifications.pageInfo.endCursor");
        GraphQlResponse second = list(owner, 2, cursor);
        String cursor2 = second.path("$.data.notifications.pageInfo.endCursor");
        GraphQlResponse third = list(owner, 2, cursor2);

        assertThat((Boolean) first.path("$.data.notifications.pageInfo.hasNextPage")).isTrue();
        assertThat((Boolean) third.path("$.data.notifications.pageInfo.hasNextPage")).isFalse();
        List<String> seen = new ArrayList<>();
        for (GraphQlResponse page : List.of(first, second, third)) {
            seen.addAll(page.path("$.data.notifications.edges[*].node.actor.id"));
        }
        List<String> expected = new ArrayList<>(actors);
        java.util.Collections.reverse(expected);
        assertThat(seen).isEqualTo(expected);
    }

    @Test
    void aPageStaysFullWhenTheNewestNotificationsAreHidden_D64() {
        TestUser owner = createSignedInUser();
        TestUser blocked = createSignedInUser();
        List<TestUser> visible = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            TestUser actor = createSignedInUser();
            visible.add(actor);
            follow(actor, owner);
            clock.advance(Duration.ofSeconds(1));
        }
        follow(blocked, owner);
        arrangeBlock(owner, blocked);

        GraphQlResponse page = list(owner, 2, null);

        assertThat((List<?>) page.path("$.data.notifications.edges")).hasSize(2);
        assertThat((Boolean) page.path("$.data.notifications.pageInfo.hasNextPage")).isTrue();
    }

    @Test
    void invalidArgumentsAreValidationFailures() {
        TestUser owner = createSignedInUser();

        assertThat(list(owner, 0, null).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(list(owner, 51, null).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(list(owner, 10, "not-a-cursor").errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(one(owner, "nope").errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(markRead(owner, "nope").errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void everyOperationNeedsASignIn() {
        assertThat(graphql("{ notifications { edges { cursor } } }").errorCode()).isEqualTo("UNAUTHENTICATED");
        assertThat(graphql("{ unreadNotificationCount }").errorCode()).isEqualTo("UNAUTHENTICATED");
        assertThat(graphql("mutation { markAllNotificationsRead { unreadCount } }").errorCode())
                .isEqualTo("UNAUTHENTICATED");
    }

    // ---- delivery problems never fail the business operation -------------------------------------

    @Test
    void aProblemWhileRecordingANotificationDoesNotFailOrRollBackTheBusinessOperation_BR15_6() {
        TestUser owner = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID checkIn = checkIn(owner);
        // Every new notification row is refused by the database: the listener path fails.
        jdbc.execute("ALTER TABLE notification ADD CONSTRAINT ck_notification_test_refuse CHECK (false) NOT VALID");
        try {
            GraphQlResponse like = like(other, checkIn);
            GraphQlResponse comment = comment(other, checkIn, "still stored");
            GraphQlResponse follow = follow(other, owner);

            assertThat(like.value("$.errors")).as(like.body()).isNull();
            assertThat(comment.value("$.errors")).as(comment.body()).isNull();
            assertThat(follow.value("$.errors")).as(follow.body()).isNull();
        } finally {
            jdbc.execute("ALTER TABLE notification DROP CONSTRAINT ck_notification_test_refuse");
        }

        assertThat(count("SELECT count(*) FROM checkin_like WHERE checkin_id = ?", checkIn)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM comment WHERE checkin_id = ?", checkIn)).isEqualTo(1);
        assertThat(count("SELECT like_count * 10 + comment_count FROM checkin WHERE id = ?", checkIn)).isEqualTo(11);
        assertThat(count("SELECT count(*) FROM user_follow WHERE follower_id = ?", other.id())).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM notification")).isZero();
        assertThat(count("SELECT count(*) FROM checkin_like_notice")).as("the like memory rolled back with it").isZero();
    }

}
