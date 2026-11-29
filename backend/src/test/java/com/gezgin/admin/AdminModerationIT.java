package com.gezgin.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** ADM-6, BR-20.2, BR-20.3, BR-20.5, BR-6: reports, the removal of content, flagged check-ins and feedback. */
class AdminModerationIT extends AdminTestBase {

    static final String REPORTS = """
            query($status: ReportStatus, $type: ReportTargetType, $first: Int, $after: String) {
              adminReports(status: $status, targetType: $type, first: $first, after: $after) {
                edges { cursor node { id reporterId reporterUsername subjectUserId subjectUsername targetType targetId reason note
                                      status resolvedBy resolvedAt resolutionNote createdAt
                                      target { exists deleted description } } }
                pageInfo { hasNextPage endCursor } } }""";
    static final String RESOLVE = """
            mutation($i: AdminResolveReportInput!) { adminResolveReport(input: $i) {
                id status resolvedBy resolvedAt resolutionNote } }""";
    static final String REMOVE = """
            mutation($i: AdminRemoveContentInput!) { adminRemoveContent(input: $i) { removed resolvedReports } }""";

    private static final Instant T0 = com.gezgin.support.MutableClock.START;

    private UUID report(TestUser reporter, TestUser subject, String type, UUID target, String reason, int minutesAfterStart) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO report (id, reporter_id, subject_user_id, target_type, target_id, reason, note, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, 'a note', 'OPEN', ?)""", id, reporter.id(), subject.id(), type, target, reason,
                OffsetDateTime.ofInstant(T0.plusSeconds(60L * minutesAfterStart), ZoneOffset.UTC));
        return id;
    }

    private UUID comment(TestUser author, UUID checkIn, String body) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO comment (id, checkin_id, author_id, body, created_at) VALUES (?, ?, ?, ?, now())", id, checkIn,
                author.id(), body);
        jdbc.update("UPDATE checkin SET comment_count = comment_count + 1 WHERE id = ?", checkIn);
        return id;
    }

    /** A check-in with {@code photos} uploaded photos, through the real operations. Returns the check-in and the media ids. */
    private record Posted(UUID checkIn, List<UUID> media) {}

    private Posted checkInWithPhotos(TestUser user, UUID place, int photos) {
        List<String> media = new ArrayList<>();
        for (int i = 0; i < photos; i++) {
            media.add(idOf(uploadJpeg(token(user))).toString());
        }
        double[] at = jdbc.queryForObject("SELECT latitude, longitude FROM place WHERE id = ?",
                (rs, n) -> new double[] {rs.getDouble(1), rs.getDouble(2)}, place);
        Map<String, Object> input = new HashMap<>();
        input.put("clientRequestId", UUID.randomUUID().toString());
        input.put("placeId", place.toString());
        input.put("position", Map.of("latitude", at[0], "longitude", at[1], "accuracyMeters", 10.0, "isMocked", false));
        input.put("mediaIds", media);
        GraphQlResponse response = as(user, "mutation($input: CreateCheckInInput!) { createCheckIn(input: $input) { checkIn { id } } }",
                Map.of("input", input));
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        return new Posted(UUID.fromString(response.path("$.data.createCheckIn.checkIn.id")),
                media.stream().map(UUID::fromString).toList());
    }

    // ---- the report list --------------------------------------------------------------------------------

    @Test
    void reportsAreListedByStatusAndTargetTypeNewestFirstWithATargetSummary_ADM6() {
        TestUser owner = createSignedInUser();
        TestUser reporter = createSignedInUser();
        UUID place = place("Galata Tower " + UUID.randomUUID(), ISTANBUL_LAT, ISTANBUL_LNG);
        Posted post = checkInWithPhotos(owner, place, 1);
        jdbc.update("UPDATE checkin SET caption = 'A view of the old town' WHERE id = ?", post.checkIn());
        UUID comment = comment(owner, post.checkIn(), "nice weather today");
        UUID onUser = report(reporter, owner, "USER", owner.id(), "HARASSMENT", 1);
        UUID onCheckIn = report(reporter, owner, "CHECKIN", post.checkIn(), "SPAM", 2);
        UUID onComment = report(reporter, owner, "COMMENT", comment, "INAPPROPRIATE", 3);
        UUID onPhoto = report(reporter, owner, "PHOTO", post.media().get(0), "FAKE", 4);
        UUID resolved = report(createSignedInUser(), owner, "USER", owner.id(), "OTHER", 5);
        jdbc.update("UPDATE report SET status = 'DISMISSED', resolved_by = ?, resolved_at = now() WHERE id = ?", admin.id(), resolved);

        GraphQlResponse open = adminOk(REPORTS, new HashMap<>());
        assertThat(open.<List<String>>path("$.data.adminReports.edges[*].node.id"))
                .containsExactly(onPhoto.toString(), onComment.toString(), onCheckIn.toString(), onUser.toString());
        Map<String, Object> userRow = open.path("$.data.adminReports.edges[3].node");
        assertThat(userRow).containsEntry("targetType", "USER").containsEntry("reason", "HARASSMENT").containsEntry("note", "a note")
                .containsEntry("status", "OPEN").containsEntry("reporterId", reporter.id().toString())
                .containsEntry("subjectUserId", owner.id().toString());
        assertThat(userRow.get("resolvedAt")).isNull();
        assertThat(open.<Map<String, Object>>path("$.data.adminReports.edges[3].node.target"))
                .containsEntry("exists", true).containsEntry("deleted", false).containsEntry("description", username(owner));
        assertThat(open.<String>path("$.data.adminReports.edges[2].node.target.description"))
                .startsWith("Galata Tower").endsWith("A view of the old town");
        assertThat(open.<String>path("$.data.adminReports.edges[1].node.target.description")).isEqualTo("nice weather today");
        assertThat(open.<String>path("$.data.adminReports.edges[0].node.target.description")).startsWith("Galata Tower");

        Map<String, Object> variables = new HashMap<>();
        variables.put("type", "COMMENT");
        assertThat(adminOk(REPORTS, variables).<List<String>>path("$.data.adminReports.edges[*].node.id"))
                .containsExactly(onComment.toString());
        variables = new HashMap<>();
        variables.put("status", "DISMISSED");
        GraphQlResponse dismissed = adminOk(REPORTS, variables);
        assertThat(dismissed.<List<String>>path("$.data.adminReports.edges[*].node.id")).containsExactly(resolved.toString());
        assertThat(dismissed.<String>path("$.data.adminReports.edges[0].node.resolvedBy")).isEqualTo(admin.id().toString());
        variables = new HashMap<>();
        variables.put("status", "ACTIONED");
        assertThat(adminOk(REPORTS, variables).<List<Object>>path("$.data.adminReports.edges")).isEmpty();

        variables = new HashMap<>();
        variables.put("first", 3);
        GraphQlResponse firstPage = adminOk(REPORTS, variables);
        assertThat((Boolean) firstPage.path("$.data.adminReports.pageInfo.hasNextPage")).isTrue();
        variables.put("after", firstPage.path("$.data.adminReports.pageInfo.endCursor"));
        GraphQlResponse secondPage = adminOk(REPORTS, variables);
        assertThat(secondPage.<List<String>>path("$.data.adminReports.edges[*].node.id")).containsExactly(onUser.toString());
        assertThat((Boolean) secondPage.path("$.data.adminReports.pageInfo.hasNextPage")).isFalse();
    }

    private String username(TestUser user) {
        return jdbc.queryForObject("SELECT username FROM user_account WHERE id = ?", String.class, user.id());
    }

    @Test
    void theSummaryOfATargetThatIsGoneSaysSo_ADM6() {
        TestUser owner = createSignedInUser();
        TestUser reporter = createSignedInUser();
        Posted post = checkInWithPhotos(owner, place(), 0);
        report(reporter, owner, "CHECKIN", post.checkIn(), "SPAM", 1);
        report(reporter, owner, "CHECKIN", UUID.randomUUID(), "SPAM", 2);
        jdbc.update("UPDATE checkin SET deleted_at = now() WHERE id = ?", post.checkIn());

        GraphQlResponse response = adminOk(REPORTS, new HashMap<>());
        assertThat(response.<Boolean>path("$.data.adminReports.edges[1].node.target.exists")).isTrue();
        assertThat(response.<Boolean>path("$.data.adminReports.edges[1].node.target.deleted")).isTrue();
        assertThat(response.<Boolean>path("$.data.adminReports.edges[0].node.target.exists")).isFalse();
    }

    // ---- resolving --------------------------------------------------------------------------------------

    @Test
    void resolvingSetsStatusResolverAndTimeTogetherAndTheNoteIsOptional_BR20_2() {
        TestUser owner = createSignedInUser();
        TestUser reporter = createSignedInUser();
        UUID actioned = report(reporter, owner, "USER", owner.id(), "SPAM", 1);
        UUID dismissed = report(createSignedInUser(), owner, "USER", owner.id(), "FAKE", 2);
        clock.advance(java.time.Duration.ofHours(3));

        GraphQlResponse first = adminOk(RESOLVE, Map.of("i", Map.of("reportId", actioned.toString(), "status", "ACTIONED",
                "note", "  confirmed  ")));
        assertThat(first.<String>path("$.data.adminResolveReport.status")).isEqualTo("ACTIONED");
        assertThat(first.<String>path("$.data.adminResolveReport.resolvedBy")).isEqualTo(admin.id().toString());
        assertThat(first.<String>path("$.data.adminResolveReport.resolutionNote")).isEqualTo("confirmed");
        Map<String, Object> row = jdbc.queryForMap("SELECT status, resolved_by, resolved_at, resolution_note FROM report WHERE id = ?",
                actioned);
        assertThat(row).containsEntry("status", "ACTIONED").containsEntry("resolved_by", admin.id());
        assertThat(((java.sql.Timestamp) row.get("resolved_at")).toInstant()).isEqualTo(clock.instant());

        GraphQlResponse second = adminOk(RESOLVE, Map.of("i", Map.of("reportId", dismissed.toString(), "status", "DISMISSED")));
        assertThat(second.<String>path("$.data.adminResolveReport.resolutionNote")).isNull();
        assertThat(audit("REPORT_RESOLVE")).isEqualTo(2);
        // The audit row holds the state change and whether there was a note, not the note itself.
        String after = jdbc.queryForObject("SELECT after_json::text FROM admin_audit_log WHERE entity_id = ?", String.class, actioned);
        assertThat(after).contains("\"status\": \"ACTIONED\"").contains("\"hasNote\": true").doesNotContain("confirmed");
        // A reporter can report the same target again once the earlier report is resolved (BR-20.1).
        assertThat(as(reporter, "mutation($t: ID!) { reportContent(input: {targetType: USER, targetId: $t, reason: SPAM}) { alreadyReported } }",
                Map.of("t", owner.id().toString())).<Boolean>path("$.data.reportContent.alreadyReported")).isFalse();
    }

    @Test
    void aReportIsResolvedOnceAndInputIsValidated_BR20_2() {
        TestUser owner = createSignedInUser();
        UUID id = report(createSignedInUser(), owner, "USER", owner.id(), "SPAM", 1);
        assertThat(violations(admin(RESOLVE, Map.of("i", Map.of("reportId", id.toString(), "status", "OPEN")))))
                .containsExactly("status/NotAllowed");
        assertThat(violations(admin(RESOLVE, Map.of("i", Map.of("reportId", id.toString(), "status", "ACTIONED",
                "note", "x".repeat(501)))))).containsExactly("note/Size");
        assertThat(admin(RESOLVE, Map.of("i", Map.of("reportId", UUID.randomUUID().toString(), "status", "ACTIONED"))).errorCode())
                .isEqualTo("NOT_FOUND");
        assertThat(admin(RESOLVE, Map.of("i", Map.of("reportId", "nope", "status", "ACTIONED"))).errorCode())
                .isEqualTo("VALIDATION_FAILED");
        assertThat(count("SELECT count(*) FROM report WHERE status = 'OPEN'")).isEqualTo(1);
        assertThat(audit("REPORT_RESOLVE")).isZero();

        adminOk(RESOLVE, Map.of("i", Map.of("reportId", id.toString(), "status", "DISMISSED")));
        assertThat(violations(admin(RESOLVE, Map.of("i", Map.of("reportId", id.toString(), "status", "ACTIONED")))))
                .containsExactly("reportId/AlreadyResolved");
        assertThat(count("SELECT count(*) FROM report WHERE status = 'DISMISSED'")).isEqualTo(1);
    }

    @Test
    void resolvingWithTheSameTargetFlagResolvesEveryOpenReportOnTheTarget_ADM6() {
        TestUser owner = createSignedInUser();
        UUID target = UUID.randomUUID();
        UUID one = report(createSignedInUser(), owner, "CHECKIN", target, "SPAM", 1);
        UUID two = report(createSignedInUser(), owner, "CHECKIN", target, "FAKE", 2);
        UUID elsewhere = report(createSignedInUser(), owner, "CHECKIN", UUID.randomUUID(), "SPAM", 3);

        adminOk(RESOLVE, Map.of("i", Map.of("reportId", one.toString(), "status", "ACTIONED", "resolveSameTarget", true)));
        assertThat(count("SELECT count(*) FROM report WHERE status = 'ACTIONED' AND resolved_by = ?", admin.id())).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT status FROM report WHERE id = ?", String.class, two)).isEqualTo("ACTIONED");
        assertThat(jdbc.queryForObject("SELECT status FROM report WHERE id = ?", String.class, elsewhere)).isEqualTo("OPEN");
        assertThat(audit("REPORT_RESOLVE")).isEqualTo(1);
    }

    // ---- removing content: the effects equal an owner deletion ----------------------------------------------

    /** What an owner deletion changes, as numbers a test can compare between two identical users. */
    private Map<String, Object> effects(TestUser user, UUID checkIn) {
        Map<String, Object> effects = new TreeMap<>();
        effects.putAll(jdbc.queryForMap("""
                SELECT checkin_count, unique_place_count, city_count, country_count, total_points, badge_count,
                       challenge_completed_count FROM user_stats WHERE user_id = ?""", user.id()));
        effects.put("deletedAt", jdbc.queryForObject("SELECT deleted_at IS NOT NULL FROM checkin WHERE id = ?", Boolean.class, checkIn));
        effects.put("photoRows", count("SELECT count(*) FROM checkin_photo WHERE checkin_id = ?", checkIn));
        effects.put("mediaRows", count("SELECT count(*) FROM media_object WHERE owner_id = ?", user.id()));
        effects.put("visitRows", count("SELECT count(*) FROM user_place_visit WHERE user_id = ? AND visit_count > 0", user.id()));
        effects.put("earnedBadges", count("SELECT count(*) FROM earned_badge WHERE user_id = ?", user.id()));
        effects.put("ledger", jdbc.queryForList("SELECT reason || ':' || amount FROM point_transaction WHERE user_id = ? ORDER BY 1",
                String.class, user.id()));
        effects.put("monthlyPoints", jdbc.queryForList("SELECT points FROM user_monthly_points WHERE user_id = ?", Integer.class,
                user.id()));
        effects.put("challengeRows", count("SELECT count(*) FROM user_challenge WHERE user_id = ? AND status = 'COMPLETED'", user.id()));
        return effects;
    }

    @Test
    void removingACheckInHasTheEffectsOfTheOwnersDelete_BR6() {
        // A challenge that the first check-in completes, so that "completed stays, points stay" is part of the comparison.
        adminOk(AdminChallengesIT.CREATE, Map.of("input", AdminChallengesIT.template("TEST_ADM_REMOVE_CH", "TOTAL_CHECKINS", 1, Map.of())));
        TestUser byOwner = createSignedInUser();
        TestUser byAdmin = createSignedInUser();
        Posted ownerPost = checkInWithPhotos(byOwner, place(), 2);
        Posted adminPost = checkInWithPhotos(byAdmin, place(), 2);
        assertThat(effects(byOwner, ownerPost.checkIn())).usingRecursiveComparison().ignoringFields("deletedAt")
                .isEqualTo(effects(byAdmin, adminPost.checkIn()));
        assertThat(count("SELECT count(*) FROM earned_badge WHERE user_id = ?", byOwner.id())).isPositive();

        assertThat(as(byOwner, "mutation($i: DeleteCheckInInput!) { deleteCheckIn(input: $i) { success } }",
                Map.of("i", Map.of("checkInId", ownerPost.checkIn().toString()))).value("$.errors")).isNull();
        GraphQlResponse removed = adminOk(REMOVE, Map.of("i", Map.of("targetType", "CHECKIN",
                "targetId", adminPost.checkIn().toString(), "reason", "SPAM")));
        assertThat(removed.<Boolean>path("$.data.adminRemoveContent.removed")).isTrue();

        Map<String, Object> expected = effects(byOwner, ownerPost.checkIn());
        Map<String, Object> actual = effects(byAdmin, adminPost.checkIn());
        assertThat(actual).isEqualTo(expected);
        assertThat(actual).containsEntry("deletedAt", true).containsEntry("photoRows", 0).containsEntry("mediaRows", 0)
                .containsEntry("checkin_count", 0);
        assertThat(count("SELECT count(*) FROM earned_badge WHERE user_id = ?", byAdmin.id())).as("badges are kept").isPositive();
        assertThat(count("SELECT count(*) FROM point_transaction WHERE user_id = ? AND reason = 'REVERSAL'", byAdmin.id()))
                .isEqualTo(count("SELECT count(*) FROM point_transaction WHERE user_id = ? AND reason = 'REVERSAL'", byOwner.id()))
                .isPositive();

        // Repeating it is a success that changes nothing; the removal is audited with its reason and no content.
        GraphQlResponse again = adminOk(REMOVE, Map.of("i", Map.of("targetType", "CHECKIN",
                "targetId", adminPost.checkIn().toString(), "reason", "SPAM")));
        assertThat(again.<Boolean>path("$.data.adminRemoveContent.removed")).isFalse();
        assertThat(effects(byAdmin, adminPost.checkIn())).isEqualTo(expected);
        assertThat(audit("CONTENT_REMOVE")).isEqualTo(2);
        Map<String, Object> row = jdbc.queryForMap("SELECT entity_type, entity_id, after_json::text AS a FROM admin_audit_log"
                + " WHERE after_json->>'removed' = 'true'");
        assertThat(row).containsEntry("entity_type", "CHECKIN").containsEntry("entity_id", adminPost.checkIn());
        assertThat((String) row.get("a")).contains("\"reason\": \"SPAM\"").contains("\"removed\": true");
    }

    @Test
    void removingACommentCorrectsTheCounterAsTheDeleteByTheOwnerDoes_BR14_5() {
        TestUser owner = createSignedInUser();
        TestUser author = createSignedInUser();
        Posted post = checkInWithPhotos(owner, place(), 0);
        UUID comment = comment(author, post.checkIn(), "removable");
        UUID other = comment(author, post.checkIn(), "stays");

        GraphQlResponse removed = adminOk(REMOVE, Map.of("i", Map.of("targetType", "COMMENT", "targetId", comment.toString(),
                "reason", "HARASSMENT")));
        assertThat(removed.<Boolean>path("$.data.adminRemoveContent.removed")).isTrue();
        assertThat(count("SELECT comment_count FROM checkin WHERE id = ?", post.checkIn())).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM comment WHERE id = ? AND deleted_at IS NOT NULL", comment)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM comment WHERE id = ? AND deleted_at IS NULL", other)).isEqualTo(1);
        // Gone for readers, like an owner's delete.
        GraphQlResponse comments = as(owner, "query($id: ID!) { comments(checkInId: $id) { edges { node { id } } } }",
                Map.of("id", post.checkIn().toString()));
        assertThat(comments.<List<String>>path("$.data.comments.edges[*].node.id")).containsExactly(other.toString());
        // Again: idempotent, no second decrement.
        assertThat(adminOk(REMOVE, Map.of("i", Map.of("targetType", "COMMENT", "targetId", comment.toString(), "reason", "SPAM")))
                .<Boolean>path("$.data.adminRemoveContent.removed")).isFalse();
        assertThat(count("SELECT comment_count FROM checkin WHERE id = ?", post.checkIn())).isEqualTo(1);
        assertThat(audit("CONTENT_REMOVE")).isEqualTo(2);
    }

    @Test
    void removingAPhotoDeletesItsRowAndFileAndKeepsTheRestOfTheCheckIn_BR17() {
        TestUser owner = createSignedInUser();
        Posted post = checkInWithPhotos(owner, place(), 3);
        int photoCount = count("SELECT photo_count FROM checkin WHERE id = ?", post.checkIn());

        GraphQlResponse removed = adminOk(REMOVE, Map.of("i", Map.of("targetType", "PHOTO",
                "targetId", post.media().get(1).toString(), "reason", "INAPPROPRIATE")));
        assertThat(removed.<Boolean>path("$.data.adminRemoveContent.removed")).isTrue();
        assertThat(jdbc.queryForList("SELECT media_id FROM checkin_photo WHERE checkin_id = ? ORDER BY position", UUID.class,
                post.checkIn())).containsExactly(post.media().get(0), post.media().get(2));
        assertThat(jdbc.queryForList("SELECT position FROM checkin_photo WHERE checkin_id = ? ORDER BY position", Integer.class,
                post.checkIn())).containsExactly(0, 1);
        assertThat(count("SELECT count(*) FROM media_object WHERE id = ?", post.media().get(1))).isZero();
        assertThat(count("SELECT photo_count FROM checkin WHERE id = ?", post.checkIn())).as("BR-4.8: unchanged").isEqualTo(photoCount);
        assertThat(count("SELECT count(*) FROM checkin WHERE id = ? AND deleted_at IS NULL", post.checkIn())).isEqualTo(1);
        assertThat(admin(REMOVE, Map.of("i", Map.of("targetType", "PHOTO", "targetId", post.media().get(1).toString(),
                "reason", "SPAM"))).errorCode()).as("a photo that is gone is unknown").isEqualTo("NOT_FOUND");
        assertThat(audit("CONTENT_REMOVE")).isEqualTo(1);
    }

    @Test
    void removingContentCanResolveTheOpenReportsOnItInTheSameOperation_ADM6() {
        TestUser owner = createSignedInUser();
        Posted post = checkInWithPhotos(owner, place(), 0);
        UUID one = report(createSignedInUser(), owner, "CHECKIN", post.checkIn(), "SPAM", 1);
        UUID two = report(createSignedInUser(), owner, "CHECKIN", post.checkIn(), "FAKE", 2);
        UUID other = report(createSignedInUser(), owner, "USER", owner.id(), "SPAM", 3);

        GraphQlResponse response = adminOk(REMOVE, Map.of("i", Map.of("targetType", "CHECKIN", "targetId", post.checkIn().toString(),
                "reason", "SPAM", "resolveOpenReports", true)));
        assertThat(response.<Integer>path("$.data.adminRemoveContent.resolvedReports")).isEqualTo(2);
        for (UUID id : List.of(one, two)) {
            assertThat(jdbc.queryForMap("SELECT status, resolved_by FROM report WHERE id = ?", id))
                    .containsEntry("status", "ACTIONED").containsEntry("resolved_by", admin.id());
        }
        assertThat(jdbc.queryForObject("SELECT status FROM report WHERE id = ?", String.class, other)).isEqualTo("OPEN");
        assertThat(audit("CONTENT_REMOVE")).isEqualTo(1);
        assertThat(audit("REPORT_RESOLVE")).as("one operation, one audit row").isZero();
    }

    @Test
    void removalInputIsValidated_ADM6() {
        assertThat(violations(admin(REMOVE, Map.of("i", Map.of("targetType", "USER", "targetId", UUID.randomUUID().toString(),
                "reason", "SPAM"))))).containsExactly("targetType/NotAllowed");
        assertThat(admin(REMOVE, Map.of("i", Map.of("targetType", "CHECKIN", "targetId", UUID.randomUUID().toString(),
                "reason", "SPAM"))).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(admin(REMOVE, Map.of("i", Map.of("targetType", "COMMENT", "targetId", UUID.randomUUID().toString(),
                "reason", "SPAM"))).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(admin(REMOVE, Map.of("i", Map.of("targetType", "CHECKIN", "targetId", "nope", "reason", "SPAM"))).errorCode())
                .isEqualTo("VALIDATION_FAILED");
        assertThat(audit("CONTENT_REMOVE")).isZero();
    }

    // ---- flagged check-ins and feedback ----------------------------------------------------------------

    @Test
    void flaggedCheckInsAreListedNewestFirstWithoutTheDeletedOnes_BR3_9() {
        TestUser user = createSignedInUser();
        UUID placeA = place("Flag A " + UUID.randomUUID(), ISTANBUL_LAT, ISTANBUL_LNG);
        UUID placeB = place("Flag B " + UUID.randomUUID(), ISTANBUL_LAT + 0.02, ISTANBUL_LNG);
        UUID plain = checkInOk(user, place());
        clock.advance(java.time.Duration.ofHours(13));
        UUID first = checkInOk(user, placeA);
        clock.advance(java.time.Duration.ofHours(13));
        UUID second = checkInOk(user, placeB);
        clock.advance(java.time.Duration.ofHours(13));
        UUID gone = checkInOk(user, place());
        jdbc.update("UPDATE checkin SET moderation_flag = 'MOCKED_LOCATION' WHERE id IN (?, ?)", first, gone);
        jdbc.update("UPDATE checkin SET moderation_flag = 'IMPLAUSIBLE_TRAVEL' WHERE id = ?", second);
        jdbc.update("UPDATE checkin SET deleted_at = now() WHERE id = ?", gone);

        String query = """
                query($first: Int, $after: String) { adminFlaggedCheckIns(first: $first, after: $after) {
                    edges { node { id userId username placeId placeName flag scoringEligible createdAt } }
                    pageInfo { hasNextPage endCursor } } }""";
        GraphQlResponse all = adminOk(query, new HashMap<>());
        assertThat(all.<List<String>>path("$.data.adminFlaggedCheckIns.edges[*].node.id"))
                .containsExactly(second.toString(), first.toString());
        assertThat(all.<String>path("$.data.adminFlaggedCheckIns.edges[0].node.flag")).isEqualTo("IMPLAUSIBLE_TRAVEL");
        assertThat(all.<String>path("$.data.adminFlaggedCheckIns.edges[1].node.placeName")).startsWith("Flag A");
        assertThat(all.<String>path("$.data.adminFlaggedCheckIns.edges[1].node.username")).isEqualTo(username(user));
        assertThat(plain).isNotNull();
        Map<String, Object> variables = new HashMap<>();
        variables.put("first", 1);
        GraphQlResponse page = adminOk(query, variables);
        assertThat((Boolean) page.path("$.data.adminFlaggedCheckIns.pageInfo.hasNextPage")).isTrue();
        variables.put("after", page.path("$.data.adminFlaggedCheckIns.pageInfo.endCursor"));
        assertThat(adminOk(query, variables).<List<String>>path("$.data.adminFlaggedCheckIns.edges[*].node.id"))
                .containsExactly(first.toString());
    }

    @Test
    void feedbackIsListedNewestFirstWithItsAuthorAndVersion_BR20_5() {
        TestUser one = createSignedInUser();
        TestUser two = createSignedInUser();
        jdbc.update("INSERT INTO feedback (id, user_id, body, app_version, created_at) VALUES (?, ?, 'older note', '1.0.0', ?)",
                UUID.randomUUID(), one.id(), OffsetDateTime.ofInstant(T0, ZoneOffset.UTC));
        jdbc.update("INSERT INTO feedback (id, user_id, body, app_version, created_at) VALUES (?, ?, 'newer note', '1.1.0', ?)",
                UUID.randomUUID(), two.id(), OffsetDateTime.ofInstant(T0.plusSeconds(60), ZoneOffset.UTC));
        String query = """
                query($first: Int, $after: String) { adminFeedback(first: $first, after: $after) {
                    edges { node { userId username body appVersion createdAt } } pageInfo { hasNextPage endCursor } } }""";
        GraphQlResponse all = adminOk(query, new HashMap<>());
        assertThat(all.<List<String>>path("$.data.adminFeedback.edges[*].node.body")).containsExactly("newer note", "older note");
        assertThat(all.<String>path("$.data.adminFeedback.edges[0].node.appVersion")).isEqualTo("1.1.0");
        assertThat(all.<String>path("$.data.adminFeedback.edges[0].node.username")).isEqualTo(username(two));
        Map<String, Object> variables = new HashMap<>();
        variables.put("first", 1);
        GraphQlResponse page = adminOk(query, variables);
        variables.put("after", page.path("$.data.adminFeedback.pageInfo.endCursor"));
        assertThat(adminOk(query, variables).<List<String>>path("$.data.adminFeedback.edges[*].node.body")).containsExactly("older note");
        assertThat(count("SELECT count(*) FROM admin_audit_log")).as("reads are not audited").isZero();
    }
}
