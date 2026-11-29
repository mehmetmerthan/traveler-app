package com.gezgin.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.settings.Settings;
import com.gezgin.common.text.TextFolding;
import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.MediaTestBase;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Reports (BR-20.1, BR-20.2, PRD section 27): targets, visibility of the target, own content, one open report per reporter and
 * target (also under concurrency), the note, the rate limit and the erasure with the account (DATA_MODEL section 9).
 */
class ReportIT extends MediaTestBase {

    private static final String PAYLOAD = "reportId status alreadyReported";

    @Autowired
    ReportAccountEraser eraser;

    @BeforeEach
    void relaxCheckInLimits() {
        settings.set(Settings.CHECKIN_MAX_PER_HOUR, 1000, null);
        settings.set(Settings.CHECKIN_MAX_PER_DAY, 1000, null);
    }

    // ---- fixtures ----------------------------------------------------------------------------------

    private String token(TestUser user) {
        return freshToken(user);
    }

    private void makePrivate(TestUser user) {
        jdbc.update("UPDATE user_profile SET is_private = true WHERE user_id = ?", user.id());
    }

    private void suspend(TestUser user) {
        jdbc.update("UPDATE user_account SET suspended_at = now() WHERE id = ?", user.id());
    }

    private void arrangeBlock(TestUser blocker, TestUser blocked) {
        jdbc.update("INSERT INTO user_block (blocker_id, blocked_id, created_at) VALUES (?, ?, now())",
                blocker.id(), blocked.id());
    }

    private void arrangeFollow(TestUser follower, TestUser followee) {
        jdbc.update("INSERT INTO user_follow (follower_id, followee_id, created_at) VALUES (?, ?, now())",
                follower.id(), followee.id());
    }

    private UUID place() {
        UUID id = UUID.randomUUID();
        String name = "Place " + id;
        OffsetDateTime now = OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        jdbc.update("""
                INSERT INTO place (id, provider, external_id, name, name_normalized, search_text, category_code, latitude,
                                   longitude, admin_area, province_code, country_code, last_synced_at, created_at)
                VALUES (?, 'GOOGLE', ?, ?, ?, ?, 'OTHER', 41.0, 29.0, 'Istanbul', '34', 'TR', ?, ?)""",
                id, "ref-" + id, name, TextFolding.fold(name), TextFolding.fold(name), now, now);
        return id;
    }

    /** A check-in with one photo, through the real operation: its id and the photo id. */
    private record Post(UUID checkInId, UUID photoId) {}

    private Post post(TestUser user) {
        UUID mediaId = idOf(uploadJpeg(token(user)));
        Map<String, Object> position = Map.of("latitude", 41.0, "longitude", 29.0, "accuracyMeters", 10.0, "isMocked", false);
        Map<String, Object> input = new HashMap<>();
        input.put("clientRequestId", UUID.randomUUID().toString());
        input.put("placeId", place().toString());
        input.put("position", position);
        input.put("mediaIds", List.of(mediaId.toString()));
        GraphQlResponse response = graphql("""
                mutation($input: CreateCheckInInput!) { createCheckIn(input: $input) { checkIn { id photos { id } } } }""",
                Map.of("input", input), token(user));
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        return new Post(UUID.fromString(response.path("$.data.createCheckIn.checkIn.id")),
                UUID.fromString(response.path("$.data.createCheckIn.checkIn.photos[0].id")));
    }

    private UUID comment(TestUser author, UUID checkInId) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO comment (id, checkin_id, author_id, body, created_at) VALUES (?, ?, ?, 'a comment', now())",
                id, checkInId, author.id());
        return id;
    }

    private GraphQlResponse report(TestUser reporter, String type, Object targetId, String reason, String note) {
        Map<String, Object> input = new HashMap<>();
        input.put("targetType", type);
        input.put("targetId", targetId.toString());
        input.put("reason", reason);
        input.put("note", note);
        return graphql("mutation($input: ReportContentInput!) { reportContent(input: $input) { %s } }".formatted(PAYLOAD),
                Map.of("input", input), token(reporter));
    }

    private GraphQlResponse report(TestUser reporter, String type, Object targetId) {
        return report(reporter, type, targetId, "SPAM", null);
    }

    private int reports() {
        return jdbc.queryForObject("SELECT count(*) FROM report", Integer.class);
    }

    private static void assertCreated(GraphQlResponse response) {
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat((String) response.path("$.data.reportContent.status")).isEqualTo("OPEN");
        assertThat((Boolean) response.path("$.data.reportContent.alreadyReported")).isFalse();
    }

    private static void assertViolation(GraphQlResponse response, String field, String rule) {
        assertThat(response.errorCode()).as(response.body()).isEqualTo("VALIDATION_FAILED");
        List<String> fields = response.path("$.errors[0].extensions.fields[*].field");
        List<String> rules = response.path("$.errors[0].extensions.fields[*].rule");
        assertThat(fields).contains(field);
        assertThat(rules.get(fields.indexOf(field))).isEqualTo(rule);
    }

    // ---- creating a report -------------------------------------------------------------------------

    @Test
    void everyKindOfTargetCanBeReportedAndTheReportIsStoredOpen_BR_20_1() {
        TestUser reporter = createSignedInUser();
        TestUser owner = createSignedInUser();
        Post post = post(owner);
        UUID commentId = comment(owner, post.checkInId());
        Map<String, UUID> targets = new java.util.LinkedHashMap<>();
        targets.put("USER", owner.id());
        targets.put("CHECKIN", post.checkInId());
        targets.put("COMMENT", commentId);
        targets.put("PHOTO", post.photoId());
        clock.advance(Duration.ofMinutes(5));

        for (Map.Entry<String, UUID> target : targets.entrySet()) {
            GraphQlResponse response = report(reporter, target.getKey(), target.getValue(), "HARASSMENT", "  rude  ");

            assertCreated(response);
            UUID reportId = UUID.fromString(response.path("$.data.reportContent.reportId"));
            Map<String, Object> row = jdbc.queryForMap("SELECT * FROM report WHERE id = ?", reportId);
            assertThat(row.get("reporter_id")).isEqualTo(reporter.id());
            assertThat(row.get("subject_user_id")).isEqualTo(owner.id());
            assertThat(row.get("target_type")).isEqualTo(target.getKey());
            assertThat(row.get("target_id")).isEqualTo(target.getValue());
            assertThat(row.get("reason")).isEqualTo("HARASSMENT");
            assertThat(row.get("note")).isEqualTo("rude");
            assertThat(row.get("status")).isEqualTo("OPEN");
            assertThat(row.get("resolved_by")).isNull();
            assertThat(row.get("resolved_at")).isNull();
            assertThat(((java.sql.Timestamp) row.get("created_at")).toInstant()).isEqualTo(clock.instant());
        }
        assertThat(reports()).isEqualTo(4);
    }

    @Test
    void everyReasonIsAccepted_BR_20_1() {
        TestUser reporter = createSignedInUser();
        for (String reason : new String[] {"SPAM", "INAPPROPRIATE", "HARASSMENT", "FAKE", "OTHER"}) {
            TestUser target = createSignedInUser();
            assertCreated(report(reporter, "USER", target.id(), reason, null));
            assertThat(jdbc.queryForObject("SELECT reason FROM report WHERE target_id = ?", String.class, target.id()))
                    .isEqualTo(reason);
        }
    }

    @Test
    void aPrivateUserAndAFollowedPrivateOwnersContentCanBeReportedByWhoeverSeesIt_BR_12_7() {
        TestUser stranger = createSignedInUser();
        TestUser follower = createSignedInUser();
        TestUser owner = createSignedInUser();
        Post post = post(owner);
        makePrivate(owner);
        arrangeFollow(follower, owner);

        // The profile of a private user is visible (basic identity); the content only to followers.
        assertCreated(report(stranger, "USER", owner.id()));
        assertCreated(report(follower, "CHECKIN", post.checkInId()));
        assertCreated(report(follower, "PHOTO", post.photoId()));
        assertThat(report(stranger, "CHECKIN", post.checkInId()).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(report(stranger, "PHOTO", post.photoId()).errorCode()).isEqualTo("NOT_FOUND");
    }

    // ---- duplicates --------------------------------------------------------------------------------

    @Test
    void aRepeatOnTheSameOpenTargetReturnsTheExistingReportAndChangesNothing_BR_20_1() {
        TestUser reporter = createSignedInUser();
        TestUser target = createSignedInUser();
        GraphQlResponse first = report(reporter, "USER", target.id(), "SPAM", "first note");
        assertCreated(first);

        GraphQlResponse repeat = report(reporter, "USER", target.id(), "FAKE", "second note");

        assertThat(repeat.value("$.errors")).as(repeat.body()).isNull();
        assertThat((Boolean) repeat.path("$.data.reportContent.alreadyReported")).isTrue();
        assertThat((String) repeat.path("$.data.reportContent.status")).isEqualTo("OPEN");
        assertThat((String) repeat.path("$.data.reportContent.reportId"))
                .isEqualTo(first.path("$.data.reportContent.reportId"));
        assertThat(reports()).isEqualTo(1);
        Map<String, Object> row = jdbc.queryForMap("SELECT reason, note FROM report");
        assertThat(row.get("reason")).isEqualTo("SPAM");
        assertThat(row.get("note")).isEqualTo("first note");
    }

    @Test
    void differentReportersAndDifferentTargetsAreSeparateReports_BR_20_1() {
        TestUser one = createSignedInUser();
        TestUser two = createSignedInUser();
        TestUser target = createSignedInUser();
        TestUser otherTarget = createSignedInUser();

        assertCreated(report(one, "USER", target.id()));
        assertCreated(report(two, "USER", target.id()));
        assertCreated(report(one, "USER", otherTarget.id()));

        assertThat(reports()).isEqualTo(3);
    }

    @Test
    void aResolvedReportDoesNotBlockANewOne_BR_20_1_BR_20_2() {
        TestUser reporter = createSignedInUser();
        TestUser target = createSignedInUser();
        GraphQlResponse first = report(reporter, "USER", target.id());
        assertCreated(first);
        TestUser admin = createSignedInUser("ADMIN");
        jdbc.update("UPDATE report SET status = 'DISMISSED', resolved_by = ?, resolved_at = now()", admin.id());

        GraphQlResponse again = report(reporter, "USER", target.id());

        assertCreated(again);
        assertThat((String) again.path("$.data.reportContent.reportId"))
                .isNotEqualTo(first.path("$.data.reportContent.reportId"));
        assertThat(reports()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM report WHERE status = 'OPEN'", Integer.class)).isEqualTo(1);
    }

    @Test
    void concurrentDuplicatesCreateExactlyOneReport_BR_20_1_BR_22() throws Exception {
        TestUser reporter = createSignedInUser();
        TestUser target = createSignedInUser();
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<GraphQlResponse>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                Callable<GraphQlResponse> call = () -> {
                    ready.countDown();
                    go.await();
                    return report(reporter, "USER", target.id());
                };
                futures.add(pool.submit(call));
            }
            ready.await();
            go.countDown();
            List<GraphQlResponse> responses = new ArrayList<>();
            for (Future<GraphQlResponse> future : futures) {
                responses.add(future.get(60, TimeUnit.SECONDS));
            }

            long created = 0;
            Object reportId = null;
            for (GraphQlResponse response : responses) {
                assertThat(response.value("$.errors")).as(response.body()).isNull();
                created += (Boolean) response.path("$.data.reportContent.alreadyReported") ? 0 : 1;
                Object id = response.path("$.data.reportContent.reportId");
                reportId = reportId == null ? id : reportId;
                assertThat(id).isEqualTo(reportId);
            }
            assertThat(created).isEqualTo(1);
            assertThat(reports()).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void theDatabaseAllowsOneOpenReportPerReporterAndTarget_BR_20_1() {
        TestUser reporter = createSignedInUser();
        TestUser target = createSignedInUser();
        String insert = """
                INSERT INTO report (id, reporter_id, subject_user_id, target_type, target_id, reason, status, created_at)
                VALUES (?, ?, ?, 'USER', ?, 'SPAM', ?, now())""";
        jdbc.update(insert, UUID.randomUUID(), reporter.id(), target.id(), target.id(), "OPEN");

        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                jdbc.update(insert, UUID.randomUUID(), reporter.id(), target.id(), target.id(), "OPEN"))
                .isInstanceOf(DataIntegrityViolationException.class);
        // A resolved row needs a resolution time; a second report on a resolved target is not a duplicate.
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                jdbc.update(insert, UUID.randomUUID(), reporter.id(), target.id(), target.id(), "DISMISSED"))
                .isInstanceOf(DataIntegrityViolationException.class);
        jdbc.update("""
                INSERT INTO report (id, reporter_id, subject_user_id, target_type, target_id, reason, status, resolved_at, created_at)
                VALUES (?, ?, ?, 'USER', ?, 'SPAM', 'ACTIONED', now(), now())""",
                UUID.randomUUID(), reporter.id(), target.id(), target.id());
        assertThat(reports()).isEqualTo(2);
    }

    // ---- what can be reported ----------------------------------------------------------------------

    @Test
    void ownContentAndOneselfAreNotReportable_BR_20_1() {
        TestUser user = createSignedInUser();
        Post post = post(user);
        UUID commentId = comment(user, post.checkInId());

        assertViolation(report(user, "USER", user.id()), "targetId", "OwnContent");
        assertViolation(report(user, "CHECKIN", post.checkInId()), "targetId", "OwnContent");
        assertViolation(report(user, "COMMENT", commentId), "targetId", "OwnContent");
        assertViolation(report(user, "PHOTO", post.photoId()), "targetId", "OwnContent");
        assertThat(reports()).isZero();
    }

    @Test
    void aCommentByAnotherUserOnTheReportersCheckInIsReportable() {
        TestUser reporter = createSignedInUser();
        TestUser commenter = createSignedInUser();
        Post post = post(reporter);
        UUID commentId = comment(commenter, post.checkInId());

        assertCreated(report(reporter, "COMMENT", commentId));
        assertThat(jdbc.queryForObject("SELECT subject_user_id FROM report", UUID.class)).isEqualTo(commenter.id());
    }

    @Test
    void unknownHiddenBlockedSuspendedAndDeletedTargetsAreAllNotFound_BR_12_9_BR_12_10() {
        TestUser viewer = createSignedInUser();
        Map<String, UUID> unknown = Map.of("USER", UUID.randomUUID(), "CHECKIN", UUID.randomUUID(),
                "COMMENT", UUID.randomUUID(), "PHOTO", UUID.randomUUID());
        for (Map.Entry<String, UUID> entry : unknown.entrySet()) {
            GraphQlResponse response = report(viewer, entry.getKey(), entry.getValue());
            assertThat(response.errorCode()).as("unknown " + entry.getKey()).isEqualTo("NOT_FOUND");
        }

        // The same answer, whatever hides the target: privacy, a block either way, a suspension, a deletion.
        for (String scenario : new String[] {"private", "viewerBlocked", "ownerBlocked", "suspended", "deletedCheckIn",
                "deletedComment"}) {
            TestUser owner = createSignedInUser();
            Post post = post(owner);
            UUID commentId = comment(owner, post.checkInId());
            switch (scenario) {
                case "private" -> makePrivate(owner);
                case "viewerBlocked" -> arrangeBlock(viewer, owner);
                case "ownerBlocked" -> arrangeBlock(owner, viewer);
                case "suspended" -> suspend(owner);
                case "deletedCheckIn" -> jdbc.update("UPDATE checkin SET deleted_at = now() WHERE id = ?", post.checkInId());
                case "deletedComment" -> jdbc.update("UPDATE comment SET deleted_at = now() WHERE id = ?", commentId);
                default -> throw new IllegalStateException(scenario);
            }
            Map<String, UUID> targets = new java.util.LinkedHashMap<>();
            if (List.of("viewerBlocked", "ownerBlocked", "suspended").contains(scenario)) {
                targets.put("USER", owner.id());
            }
            targets.put("CHECKIN", post.checkInId());
            targets.put("COMMENT", commentId);
            targets.put("PHOTO", post.photoId());
            for (Map.Entry<String, UUID> target : targets.entrySet()) {
                if (scenario.equals("deletedComment") && !target.getKey().equals("COMMENT")) {
                    continue;
                }
                GraphQlResponse response = report(viewer, target.getKey(), target.getValue());
                assertThat(response.errorCode()).as("%s %s: %s", scenario, target.getKey(), response.body())
                        .isEqualTo("NOT_FOUND");
                assertThat(response.body()).doesNotContain(owner.id().toString());
            }
        }
        assertThat(reports()).isZero();
    }

    @Test
    void aCommentOfABlockedAuthorOrOnAHiddenCheckInIsNotFound() {
        TestUser viewer = createSignedInUser();
        TestUser owner = createSignedInUser();
        TestUser blockedAuthor = createSignedInUser();
        Post post = post(owner);
        UUID byBlocked = comment(blockedAuthor, post.checkInId());
        arrangeBlock(viewer, blockedAuthor);

        assertThat(report(viewer, "COMMENT", byBlocked).errorCode()).isEqualTo("NOT_FOUND");
        makePrivate(owner);
        UUID byOther = comment(createSignedInUser(), post.checkInId());
        assertThat(report(viewer, "COMMENT", byOther).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(reports()).isZero();
    }

    // ---- input -------------------------------------------------------------------------------------

    @Test
    void theTargetIdAndTheNoteAreValidatedBeforeTheTargetIsLookedUp_BR_20_1() {
        TestUser reporter = createSignedInUser();
        TestUser target = createSignedInUser();

        assertViolation(report(reporter, "USER", "not-a-uuid"), "targetId", "Format");
        assertViolation(report(reporter, "USER", target.id(), "SPAM", "x".repeat(501)), "note", "Size");
        // Input errors come before NOT_FOUND.
        assertViolation(report(reporter, "USER", UUID.randomUUID(), "SPAM", "x".repeat(501)), "note", "Size");
        // Both violations are reported together.
        GraphQlResponse both = report(reporter, "USER", "bad", "SPAM", "y".repeat(501));
        List<String> fields = both.path("$.errors[0].extensions.fields[*].field");
        assertThat(fields).containsExactlyInAnyOrder("targetId", "note");
        assertThat(reports()).isZero();
    }

    @Test
    void theNoteIsTrimmedAtMostFiveHundredCodePointsAndEmptyMeansNone_BR_20_1() {
        TestUser reporter = createSignedInUser();
        TestUser a = createSignedInUser();
        TestUser b = createSignedInUser();
        TestUser c = createSignedInUser();

        assertCreated(report(reporter, "USER", a.id(), "OTHER", "x".repeat(500)));
        assertCreated(report(reporter, "USER", b.id(), "OTHER", "   "));
        assertCreated(report(reporter, "USER", c.id(), "OTHER", "  " + "😀".repeat(500) + "  "));

        assertThat(jdbc.queryForObject("SELECT length(note) FROM report WHERE target_id = ?", Integer.class, a.id()))
                .isEqualTo(500);
        assertThat(jdbc.queryForObject("SELECT note FROM report WHERE target_id = ?", String.class, b.id())).isNull();
        assertThat(jdbc.queryForObject("SELECT length(note) FROM report WHERE target_id = ?", Integer.class, c.id()))
                .isEqualTo(500);
    }

    // ---- the rate limit ----------------------------------------------------------------------------

    @Test
    void newReportsAreLimitedPerUserInASlidingHourAndRepeatsAreNotCounted_BR_20_1() {
        settings.set(Settings.REPORT_MAX_PER_HOUR, 3, null);
        TestUser reporter = createSignedInUser();
        List<TestUser> targets = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            targets.add(createSignedInUser());
        }
        assertCreated(report(reporter, "USER", targets.get(0).id()));
        clock.advance(Duration.ofMinutes(1));
        assertCreated(report(reporter, "USER", targets.get(1).id()));
        clock.advance(Duration.ofMinutes(1));
        assertCreated(report(reporter, "USER", targets.get(2).id()));
        clock.advance(Duration.ofMinutes(8));

        // At the limit: a new target is limited, until the oldest report leaves the window (50 minutes from now).
        GraphQlResponse limited = report(reporter, "USER", targets.get(3).id());
        assertThat(limited.errorCode()).isEqualTo("RATE_LIMITED");
        assertThat(((Number) limited.path("$.errors[0].extensions.retryAfterSeconds")).longValue()).isEqualTo(50 * 60);
        // A repeat is answered and not counted, even at the limit.
        GraphQlResponse repeat = report(reporter, "USER", targets.get(0).id());
        assertThat((Boolean) repeat.path("$.data.reportContent.alreadyReported")).isTrue();
        assertThat(reports()).isEqualTo(3);
        // The limit is per user.
        assertCreated(report(targets.get(4), "USER", targets.get(3).id()));

        clock.advance(Duration.ofMinutes(50));
        assertCreated(report(reporter, "USER", targets.get(3).id()));
        // The window slides: the second report leaves it one minute later, and then one more fits.
        assertThat(report(reporter, "USER", targets.get(4).id()).errorCode()).isEqualTo("RATE_LIMITED");
        clock.advance(Duration.ofMinutes(1));
        assertCreated(report(reporter, "USER", targets.get(4).id()));
    }

    @Test
    void aLimitOfZeroBlocksNewReportsButNotRepeats_BR_2() {
        TestUser reporter = createSignedInUser();
        TestUser target = createSignedInUser();
        TestUser other = createSignedInUser();
        assertCreated(report(reporter, "USER", target.id()));
        settings.set(Settings.REPORT_MAX_PER_HOUR, 0, null);

        GraphQlResponse limited = report(reporter, "USER", other.id());

        assertThat(limited.errorCode()).isEqualTo("RATE_LIMITED");
        assertThat(((Number) limited.path("$.errors[0].extensions.retryAfterSeconds")).longValue()).isEqualTo(3600);
        assertThat((Boolean) report(reporter, "USER", target.id()).path("$.data.reportContent.alreadyReported")).isTrue();
    }

    @Test
    void theLimitComesFromTheRuntimeSettingWithADefaultOfTen_BR_20_1() {
        assertThat(settings.get(Settings.REPORT_MAX_PER_HOUR)).isEqualTo(10);
        TestUser reporter = createSignedInUser();
        for (int i = 0; i < 10; i++) {
            assertCreated(report(reporter, "USER", createSignedInUser().id()));
        }
        assertThat(report(reporter, "USER", createSignedInUser().id()).errorCode()).isEqualTo("RATE_LIMITED");
    }

    // ---- account deletion --------------------------------------------------------------------------

    @Test
    void erasingAnAccountDeletesTheReportsItFiledAndTheReportsAboutIt_DATA_MODEL_9() {
        TestUser leaving = createSignedInUser();
        TestUser stays = createSignedInUser();
        TestUser third = createSignedInUser();
        Post leavingPost = post(leaving);
        assertCreated(report(leaving, "USER", stays.id()));                    // filed by the user
        assertCreated(report(stays, "USER", leaving.id()));                    // about the user
        assertCreated(report(third, "CHECKIN", leavingPost.checkInId()));      // about the user's content
        assertCreated(report(third, "PHOTO", leavingPost.photoId()));
        assertCreated(report(third, "USER", stays.id()));                      // unrelated
        assertThat(reports()).isEqualTo(5);

        eraser.erase(leaving.id());

        assertThat(reports()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT reporter_id FROM report", UUID.class)).isEqualTo(third.id());
    }

    @Test
    void theAccountRowCascadeRemovesReportsToo() {
        TestUser leaving = createSignedInUser();
        TestUser other = createSignedInUser();
        assertCreated(report(leaving, "USER", other.id()));
        assertCreated(report(other, "USER", leaving.id()));

        jdbc.update("DELETE FROM user_account WHERE id = ?", leaving.id());

        assertThat(reports()).isZero();
    }
}
