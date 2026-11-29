package com.gezgin.feed;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.settings.Settings;
import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Comments (BR-14.3 to BR-14.6, BR-13.4, BR-12.9, D-064): validation, spam control, deletion rights, lists, counts. */
class CommentsIT extends FeedTestBase {

    private static String rule(GraphQlResponse response) {
        return response.path("$.errors[0].extensions.fields[0].rule");
    }

    private static String field(GraphQlResponse response) {
        return response.path("$.errors[0].extensions.fields[0].field");
    }

    @Test
    void aCommentIsTrimmedStoredCountedAndAnnouncedToTheOwner_BR14_3_BR14_6() {
        TestUser owner = createSignedInUser();
        TestUser author = createSignedInUser();
        UUID checkIn = checkIn(owner);

        GraphQlResponse response = comment(author, checkIn, "  Güzel yer!  \n");

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat((String) response.path("$.data.addComment.comment.body")).isEqualTo("Güzel yer!");
        assertThat((String) response.path("$.data.addComment.comment.author.id")).isEqualTo(author.id().toString());
        assertThat((String) response.path("$.data.addComment.comment.checkInId")).isEqualTo(checkIn.toString());
        assertThat((Boolean) response.path("$.data.addComment.comment.viewerCanDelete")).isTrue();
        assertThat((Integer) response.path("$.data.addComment.checkIn.commentCount")).isEqualTo(1);
        assertThat(count("SELECT comment_count FROM checkin WHERE id = ?", checkIn)).isEqualTo(1);
        assertThat(events.commented).hasSize(1);
        assertThat(events.commented.get(0).ownerId()).isEqualTo(owner.id());
        assertThat(events.commented.get(0).authorId()).isEqualTo(author.id());
        assertThat(events.commented.get(0).checkInId()).isEqualTo(checkIn);
        assertThat(events.commented.get(0).commentId().toString())
                .isEqualTo(response.path("$.data.addComment.comment.id"));
    }

    @Test
    void theOwnerCommentingOnTheirOwnCheckInPublishesNothing_BR15_2() {
        TestUser owner = createSignedInUser();
        UUID checkIn = checkIn(owner);

        GraphQlResponse response = comment(owner, checkIn, "my own note");

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat((Boolean) response.path("$.data.addComment.comment.viewerCanDelete")).isTrue();
        assertThat(events.commented).isEmpty();
    }

    @Test
    void emptyAndBlankCommentsAreRejectedAndNothingIsStored_BR14_3() {
        TestUser author = createSignedInUser();
        UUID checkIn = checkIn(author);

        for (String body : new String[] {"", "   ", "\n\t "}) {
            GraphQlResponse response = comment(author, checkIn, body);
            assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
            assertThat(field(response)).isEqualTo("body");
            assertThat(rule(response)).isEqualTo("NotBlank");
        }
        assertThat(count("SELECT count(*) FROM comment")).isZero();
    }

    @Test
    void theLengthLimitComesFromTheSettingAndCountsCharactersAfterTrimming_BR14_3_BR2() {
        TestUser author = createSignedInUser();
        UUID checkIn = checkIn(author);
        settings.set(Settings.COMMENT_MAX_LENGTH, 10, null);

        assertThat(comment(author, checkIn, "1234567890").value("$.errors")).isNull();
        clock.advance(Duration.ofSeconds(31));
        GraphQlResponse tooLong = comment(author, checkIn, "12345678901");
        assertThat(tooLong.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(field(tooLong)).isEqualTo("body");
        assertThat(rule(tooLong)).isEqualTo("Size");
        // Surrogate pairs count once; the spaces around the text do not count.
        assertThat(comment(author, checkIn, "  😀😀😀😀😀😀😀😀😀😀  ")
                .value("$.errors")).isNull();
        assertThat(count("SELECT count(*) FROM comment")).isEqualTo(2);
    }

    @Test
    void commentRulesExposeTheConfiguredLength_BR2() {
        TestUser viewer = createSignedInUser();

        assertThat((Integer) graphql("{ commentRules { maxLength } }", token(viewer))
                .path("$.data.commentRules.maxLength")).isEqualTo(500);
        settings.set(Settings.COMMENT_MAX_LENGTH, 120, null);
        assertThat((Integer) graphql("{ commentRules { maxLength } }", token(viewer))
                .path("$.data.commentRules.maxLength")).isEqualTo(120);
        assertThat(graphql("{ commentRules { maxLength } }").errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void theSameTextOnTheSameCheckInWithin30SecondsIsADuplicate_BR14_4() {
        TestUser owner = createSignedInUser();
        TestUser author = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID checkIn = checkIn(owner);
        UUID elsewhere = checkIn(owner);
        assertThat(comment(author, checkIn, "same").value("$.errors")).isNull();

        clock.advance(Duration.ofSeconds(29));
        GraphQlResponse duplicate = comment(author, checkIn, " same ");
        assertThat(duplicate.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(field(duplicate)).isEqualTo("body");
        assertThat(rule(duplicate)).isEqualTo("Duplicate");
        // Another check-in, another user or another text is not a duplicate.
        assertThat(comment(author, elsewhere, "same").value("$.errors")).isNull();
        assertThat(comment(other, checkIn, "same").value("$.errors")).isNull();
        assertThat(comment(author, checkIn, "same!").value("$.errors")).isNull();
        // After the window the same text is allowed again.
        clock.advance(Duration.ofSeconds(2));
        assertThat(comment(author, checkIn, "same").value("$.errors")).isNull();
        assertThat(count("SELECT comment_count FROM checkin WHERE id = ?", checkIn)).isEqualTo(4);
        assertCountersMatchRows();
    }

    @Test
    void theDuplicateWindowEndsExactlyAt30SecondsSoACommentOfThatAgeIsNotADuplicate_BR14_4() {
        TestUser author = createSignedInUser();
        UUID checkIn = checkIn(author);
        assertThat(comment(author, checkIn, "edge").value("$.errors")).isNull();

        clock.advance(Duration.ofMillis(29_999));
        assertThat(rule(comment(author, checkIn, "edge"))).isEqualTo("Duplicate");
        clock.advance(Duration.ofMillis(1));
        // Exactly 30.000 s after the first one: no longer a duplicate (a duplicate is younger than 30 s).
        assertThat(comment(author, checkIn, "edge").value("$.errors")).isNull();
    }

    @Test
    void moreThanTheLimitInAMinuteIsRateLimitedWithARetryTime_BR14_4_BR2() {
        TestUser owner = createSignedInUser();
        TestUser author = createSignedInUser();
        UUID checkIn = checkIn(owner);
        settings.set(Settings.COMMENT_MAX_PER_MINUTE, 3, null);
        for (int i = 0; i < 3; i++) {
            assertThat(comment(author, checkIn, "c" + i).value("$.errors")).isNull();
            clock.advance(Duration.ofSeconds(10));
        }

        GraphQlResponse limited = comment(author, checkIn, "c3");

        assertThat(limited.errorCode()).isEqualTo("RATE_LIMITED");
        // The first comment was 30 s ago; it leaves the window in 30 s.
        assertThat(((Number) limited.path("$.errors[0].extensions.retryAfterSeconds")).longValue()).isEqualTo(30);
        assertThat(count("SELECT count(*) FROM comment")).isEqualTo(3);
        // Another user is not affected; the author may write again after the retry time.
        assertThat(comment(owner, checkIn, "owner").value("$.errors")).isNull();
        clock.advance(Duration.ofSeconds(30));
        assertThat(comment(author, checkIn, "c3").value("$.errors")).isNull();
        assertCountersMatchRows();
    }

    @Test
    void deletingAComment_DoesNotGiveTheRateLimitBack_BR14_4() {
        TestUser author = createSignedInUser();
        UUID checkIn = checkIn(author);
        settings.set(Settings.COMMENT_MAX_PER_MINUTE, 2, null);
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            ids.add(comment(author, checkIn, "c" + i).path("$.data.addComment.comment.id"));
        }
        ids.forEach(id -> assertThat(deleteComment(author, id).value("$.errors")).isNull());

        assertThat(comment(author, checkIn, "c2").errorCode()).isEqualTo("RATE_LIMITED");
    }

    @Test
    void theChecksRunInTheContractOrder_visibilityThenInputThenDuplicateThenRate() {
        TestUser owner = createSignedInUser();
        TestUser author = createSignedInUser();
        TestUser stranger = createSignedInUser();
        TestUser privateOwner = privateUser();
        UUID checkIn = checkIn(owner);
        UUID hidden = checkIn(privateOwner);
        settings.set(Settings.COMMENT_MAX_PER_MINUTE, 1, null);

        // An invisible check-in is NOT_FOUND even with an empty text.
        assertThat(comment(stranger, hidden, "").errorCode()).isEqualTo("NOT_FOUND");
        // Input first: an empty text on a limited user is a validation error, not RATE_LIMITED.
        assertThat(comment(author, checkIn, "once").value("$.errors")).isNull();
        assertThat(comment(author, checkIn, "  ").errorCode()).isEqualTo("VALIDATION_FAILED");
        // A duplicate is reported before the rate limit.
        GraphQlResponse duplicate = comment(author, checkIn, "once");
        assertThat(duplicate.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(rule(duplicate)).isEqualTo("Duplicate");
        assertThat(comment(author, checkIn, "twice").errorCode()).isEqualTo("RATE_LIMITED");
    }

    @Test
    void aHiddenDeletedOrUnknownCheckInCannotBeCommentedOrListed_BR13_4() {
        TestUser viewer = createSignedInUser();
        TestUser privateOwner = privateUser();
        TestUser blocksViewer = createSignedInUser();
        TestUser blockedByViewer = createSignedInUser();
        TestUser suspended = createSignedInUser();
        TestUser deleter = createSignedInUser();
        List<UUID> hidden = new ArrayList<>(List.of(checkIn(privateOwner), checkIn(blocksViewer),
                checkIn(blockedByViewer), checkIn(suspended)));
        UUID deleted = checkIn(deleter);
        deleteCheckIn(deleter, deleted);
        hidden.add(deleted);
        hidden.add(UUID.randomUUID());
        arrangeBlock(blocksViewer, viewer);
        arrangeBlock(viewer, blockedByViewer);
        suspend(suspended);

        for (UUID id : hidden) {
            assertThat(comment(viewer, id, "hello").errorCode()).as("add %s", id).isEqualTo("NOT_FOUND");
            assertThat(comments(viewer, id, null, null).errorCode()).as("list %s", id).isEqualTo("NOT_FOUND");
        }
        assertThat(count("SELECT count(*) FROM comment")).isZero();
        assertThat(events.commented).isEmpty();
    }

    @Test
    void commentsAreListedOldestFirstWithAStableCursorAndTheDeletionRights_D064() {
        TestUser owner = createSignedInUser();
        TestUser author = createSignedInUser();
        TestUser reader = createSignedInUser();
        UUID checkIn = checkIn(owner);
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            clock.advance(Duration.ofSeconds(1));
            TestUser who = i % 2 == 0 ? author : reader;
            ids.add(comment(who, checkIn, "c" + i).path("$.data.addComment.comment.id"));
        }

        GraphQlResponse one = comments(owner, checkIn, 2, null);
        // A new comment arrives between the pages: it is newer than everything listed and appears at the end.
        clock.advance(Duration.ofSeconds(1));
        ids.add(comment(author, checkIn, "c5").path("$.data.addComment.comment.id"));
        GraphQlResponse two = comments(owner, checkIn, 2, one.path("$.data.comments.pageInfo.endCursor"));
        GraphQlResponse three = comments(owner, checkIn, 2, two.path("$.data.comments.pageInfo.endCursor"));
        GraphQlResponse four = comments(owner, checkIn, 2, three.path("$.data.comments.pageInfo.endCursor"));

        List<String> seen = new ArrayList<>(ids(one, "comments"));
        seen.addAll(ids(two, "comments"));
        seen.addAll(ids(three, "comments"));
        seen.addAll(ids(four, "comments"));
        assertThat(seen).containsExactlyElementsOf(ids);
        assertThat((Boolean) one.path("$.data.comments.pageInfo.hasNextPage")).isTrue();
        assertThat((Boolean) three.path("$.data.comments.pageInfo.hasNextPage")).isFalse();
        // viewerCanDelete: the owner may delete everything, the author only their own, a reader nothing of others.
        List<Boolean> byOwner = comments(owner, checkIn, null, null).path("$.data.comments.edges[*].node.viewerCanDelete");
        assertThat(byOwner).containsOnly(true);
        List<Boolean> byAuthor = comments(author, checkIn, null, null).path("$.data.comments.edges[*].node.viewerCanDelete");
        assertThat(byAuthor).containsExactly(true, false, true, false, true, true);
        List<Boolean> byStrangerReader = comments(createSignedInUser(), checkIn, null, null)
                .path("$.data.comments.edges[*].node.viewerCanDelete");
        assertThat(byStrangerReader).containsOnly(false);
    }

    @Test
    void theAuthorAndTheOwnerMayDeleteAndNobodyElse_BR14_5() {
        TestUser owner = createSignedInUser();
        TestUser author = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID checkIn = checkIn(owner);
        String byAuthor = comment(author, checkIn, "mine").path("$.data.addComment.comment.id");
        String second = comment(author, checkIn, "also mine").path("$.data.addComment.comment.id");

        GraphQlResponse forbidden = deleteComment(other, byAuthor);
        assertThat(forbidden.errorCode()).isEqualTo("FORBIDDEN");
        assertThat(count("SELECT comment_count FROM checkin WHERE id = ?", checkIn)).isEqualTo(2);

        GraphQlResponse byAuthorDeletes = deleteComment(author, byAuthor);
        assertThat((Boolean) byAuthorDeletes.path("$.data.deleteComment.success")).isTrue();
        assertThat((Integer) byAuthorDeletes.path("$.data.deleteComment.checkIn.commentCount")).isEqualTo(1);
        GraphQlResponse byOwnerDeletes = deleteComment(owner, second);
        assertThat((Integer) byOwnerDeletes.path("$.data.deleteComment.checkIn.commentCount")).isZero();
        assertThat(count("SELECT comment_count FROM checkin WHERE id = ?", checkIn)).isZero();
        assertThat(ids(comments(owner, checkIn, null, null), "comments")).isEmpty();
        assertCountersMatchRows();
    }

    @Test
    void deletingAgainIsASuccessThatChangesNothingForTheAuthorAndTheOwner_BR14_5() {
        TestUser owner = createSignedInUser();
        TestUser author = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID checkIn = checkIn(owner);
        String id = comment(author, checkIn, "x").path("$.data.addComment.comment.id");
        comment(other, checkIn, "y");

        deleteComment(author, id);
        GraphQlResponse repeat = deleteComment(author, id);
        GraphQlResponse repeatByOwner = deleteComment(owner, id);
        GraphQlResponse byStranger = deleteComment(other, id);

        assertThat(repeat.value("$.errors")).isNull();
        assertThat((Integer) repeat.path("$.data.deleteComment.checkIn.commentCount")).isEqualTo(1);
        assertThat(repeatByOwner.value("$.errors")).isNull();
        // A deleted comment does not exist for anyone else.
        assertThat(byStranger.errorCode()).isEqualTo("NOT_FOUND");
        assertThat(count("SELECT comment_count FROM checkin WHERE id = ?", checkIn)).isEqualTo(1);
        assertCountersMatchRows();
    }

    @Test
    void unknownMalformedAndHiddenCommentsCannotBeDeleted_BR13_4() {
        TestUser owner = createSignedInUser();
        TestUser author = createSignedInUser();
        TestUser stranger = createSignedInUser();
        UUID checkIn = checkIn(owner);
        String id = comment(author, checkIn, "x").path("$.data.addComment.comment.id");

        assertThat(deleteComment(author, UUID.randomUUID().toString()).errorCode()).isEqualTo("NOT_FOUND");
        GraphQlResponse malformed = deleteComment(author, "nope");
        assertThat(malformed.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(field(malformed)).isEqualTo("commentId");
        // The owner turned private: a stranger no longer sees the check-in, so its comment is NOT_FOUND, not FORBIDDEN.
        makePrivate(owner);
        assertThat(deleteComment(stranger, id).errorCode()).isEqualTo("NOT_FOUND");
        // Blocked pair: the owner cannot see or delete the comment of a user they blocked.
        arrangeBlock(owner, author);
        assertThat(deleteComment(owner, id).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(count("SELECT count(*) FROM comment WHERE id = ?::uuid AND deleted_at IS NULL", id)).isEqualTo(1);
        // A deleted check-in hides its comments from their authors too.
        jdbc.update("DELETE FROM user_block");
        deleteCheckIn(owner, checkIn);
        assertThat(deleteComment(author, id).errorCode()).isEqualTo("NOT_FOUND");
    }

    @Test
    void commentsOfBlockedAndSuspendedAuthorsAreHiddenInBothDirectionsAndStillCounted_BR12_9_D064() {
        TestUser owner = createSignedInUser();
        TestUser viewer = createSignedInUser();
        TestUser plain = createSignedInUser();
        TestUser blockedByViewer = createSignedInUser();
        TestUser blocksViewer = createSignedInUser();
        TestUser suspended = createSignedInUser();
        UUID checkIn = checkIn(owner);
        for (TestUser author : List.of(plain, blockedByViewer, blocksViewer, suspended, viewer)) {
            clock.advance(Duration.ofSeconds(1));
            assertThat(comment(author, checkIn, "from " + author.id()).value("$.errors")).isNull();
        }
        arrangeBlock(viewer, blockedByViewer);
        arrangeBlock(blocksViewer, viewer);
        suspend(suspended);

        GraphQlResponse page = comments(viewer, checkIn, 1, null);
        GraphQlResponse all = comments(viewer, checkIn, null, null);

        // Pages are filled from visible authors only.
        assertThat((List<?>) page.path("$.data.comments.edges")).hasSize(1);
        assertThat((Boolean) page.path("$.data.comments.pageInfo.hasNextPage")).isTrue();
        List<String> authors = all.path("$.data.comments.edges[*].node.author.id");
        assertThat(authors).containsExactly(plain.id().toString(), viewer.id().toString());
        GraphQlResponse count = graphql("{ checkIn(id: \"%s\") { commentCount } }".formatted(checkIn), token(viewer));
        assertThat((Integer) count.path("$.data.checkIn.commentCount")).isEqualTo(5);
        // The blocked author does not see the viewer's comment either.
        List<String> seenByBlocker = comments(blocksViewer, checkIn, null, null).path("$.data.comments.edges[*].node.author.id");
        assertThat(seenByBlocker).doesNotContain(viewer.id().toString());
        // The rows are not deleted by a block: once it is lifted the comments come back.
        jdbc.update("DELETE FROM user_block");
        List<String> after = comments(viewer, checkIn, null, null).path("$.data.comments.edges[*].node.author.id");
        assertThat(after).contains(blockedByViewer.id().toString(), blocksViewer.id().toString());
    }

    @Test
    void aBlockedUserCannotCommentOnTheOthersCheckIn_BR12_9() {
        TestUser a = createSignedInUser();
        TestUser b = createSignedInUser();
        UUID ofA = checkIn(a);
        UUID ofB = checkIn(b);
        arrangeBlock(a, b);

        assertThat(comment(a, ofB, "hi").errorCode()).isEqualTo("NOT_FOUND");
        assertThat(comment(b, ofA, "hi").errorCode()).isEqualTo("NOT_FOUND");
        assertThat(count("SELECT count(*) FROM comment")).isZero();
    }

    @Test
    void sameTimeCommentsAreOrderedByIdAndPageAcrossTheTie() {
        TestUser owner = createSignedInUser();
        UUID checkIn = checkIn(owner);
        settings.set(Settings.COMMENT_MAX_PER_MINUTE, 100, null);
        for (int i = 0; i < 5; i++) {
            comment(createSignedInUser(), checkIn, "c" + i);
        }
        jdbc.update("UPDATE comment SET created_at = ?", java.time.OffsetDateTime.ofInstant(Instant.parse("2026-01-15T10:30:00Z"),
                java.time.ZoneOffset.UTC));
        List<String> expected = jdbc.queryForList("SELECT id::text FROM comment ORDER BY id", String.class);

        GraphQlResponse one = comments(owner, checkIn, 2, null);
        GraphQlResponse two = comments(owner, checkIn, 2, one.path("$.data.comments.pageInfo.endCursor"));
        GraphQlResponse three = comments(owner, checkIn, 2, two.path("$.data.comments.pageInfo.endCursor"));

        List<String> seen = new ArrayList<>(ids(one, "comments"));
        seen.addAll(ids(two, "comments"));
        seen.addAll(ids(three, "comments"));
        assertThat(seen).containsExactlyElementsOf(expected);
    }

    @Test
    void argumentsAreValidated() {
        TestUser viewer = createSignedInUser();
        UUID checkIn = checkIn(viewer);

        GraphQlResponse range = comments(viewer, checkIn, 51, null);
        assertThat(range.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(field(range)).isEqualTo("first");
        GraphQlResponse cursor = comments(viewer, checkIn, 5, "garbage");
        assertThat(field(cursor)).isEqualTo("after");
        GraphQlResponse id = graphql("{ comments(checkInId: \"nope\") { edges { cursor } } }", token(viewer));
        assertThat(field(id)).isEqualTo("checkInId");
        assertThat(graphql("mutation { addComment(input: { checkInId: \"%s\", body: \"x\" }) { comment { id } } }"
                .formatted(checkIn)).errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void theRetryTimeIsTheWaitUntilTheOldestRelevantCommentLeavesTheWindow() {
        Instant now = Instant.parse("2026-01-15T10:01:00Z");
        List<Instant> times = List.of(now.minusSeconds(50), now.minusSeconds(30), now.minusSeconds(5));

        assertThat(CommentService.retryAfterSeconds(times, 3, now)).isEqualTo(10);
        assertThat(CommentService.retryAfterSeconds(times, 2, now)).isEqualTo(30);
        assertThat(CommentService.retryAfterSeconds(times, 1, now)).isEqualTo(55);
        assertThat(CommentService.retryAfterSeconds(times, 0, now)).isEqualTo(60);
        assertThat(CommentService.retryAfterSeconds(List.of(now.minusMillis(59_500)), 1, now)).isEqualTo(1);
    }
}
