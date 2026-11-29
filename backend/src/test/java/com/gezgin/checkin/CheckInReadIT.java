package com.gezgin.checkin;

import org.springframework.beans.factory.annotation.Autowired;
import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.settings.Settings;
import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** PRF-4, PLC-1, BR-12.7, BR-13.2, BR-13.3, D-054: the check-in reads, their cursors and their privacy shaping. */
class CheckInReadIT extends CheckInTestBase {

    private static List<String> ids(GraphQlResponse response, String connection) {
        return response.path("$.data." + connection + ".edges[*].node.id");
    }

    private void makePrivate(TestUser user) {
        jdbc.update("UPDATE user_profile SET is_private = true WHERE user_id = ?", user.id());
    }

    // ---- checkInRules -------------------------------------------------------------------------------

    @Test
    void theRulesComeFromConfiguration_D056() {
        TestUser user = createSignedInUser();
        String query = "{ checkInRules { maxPhotos captionMaxLength maxUploadBytes } }";

        GraphQlResponse defaults = graphql(query, token(user));
        assertThat((Integer) defaults.path("$.data.checkInRules.maxPhotos")).isEqualTo(5);
        assertThat((Integer) defaults.path("$.data.checkInRules.captionMaxLength")).isEqualTo(500);
        assertThat((Integer) defaults.path("$.data.checkInRules.maxUploadBytes")).isEqualTo(5_242_880);

        settings.set(Settings.CHECKIN_MAX_PHOTOS, 3, null);
        settings.set(Settings.CHECKIN_CAPTION_MAX_LENGTH, 120, null);
        settings.set(Settings.MEDIA_MAX_UPLOAD_BYTES, 1_000_000, null);
        GraphQlResponse changed = graphql(query, token(user));
        assertThat((Integer) changed.path("$.data.checkInRules.maxPhotos")).isEqualTo(3);
        assertThat((Integer) changed.path("$.data.checkInRules.captionMaxLength")).isEqualTo(120);
        assertThat((Integer) changed.path("$.data.checkInRules.maxUploadBytes")).isEqualTo(1_000_000);
        assertThat(graphql(query).errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    // ---- checkIn(id) --------------------------------------------------------------------------------

    @Test
    void anyoneMaySeeAPublicCheckInAndOnlyTheAuthorMayChangeIt_BR13_2() {
        TestUser author = createSignedInUser();
        TestUser other = createSignedInUser();
        Map<String, Object> input = input(placeIstanbul());
        input.put("caption", "hello");
        input.put("mediaIds", List.of(idOf(uploadJpeg(token(author))).toString()));
        UUID checkIn = createOk(author, input);

        GraphQlResponse own = checkIn(author, checkIn);
        GraphQlResponse seen = checkIn(other, checkIn);

        assertThat((Boolean) own.path("$.data.checkIn.viewerCanEdit")).isTrue();
        assertThat((Boolean) own.path("$.data.checkIn.viewerCanDelete")).isTrue();
        assertThat(seen.value("$.errors")).as(seen.body()).isNull();
        assertThat((String) seen.path("$.data.checkIn.caption")).isEqualTo("hello");
        assertThat((Boolean) seen.path("$.data.checkIn.viewerCanEdit")).isFalse();
        assertThat((Boolean) seen.path("$.data.checkIn.viewerCanDelete")).isFalse();
        assertThat((String) seen.path("$.data.checkIn.author.id")).isEqualTo(author.id().toString());
        assertThat((String) seen.path("$.data.checkIn.author.viewerRelationship")).isEqualTo("NONE");
        assertThat((String) own.path("$.data.checkIn.author.viewerRelationship")).isEqualTo("SELF");
        assertThat(seen.<List<String>>path("$.data.checkIn.photos[*].id")).hasSize(1);
        // The place carries the viewer's own visit info, not the author's.
        assertThat((Integer) own.path("$.data.checkIn.place.viewerVisitCount")).isEqualTo(1);
        assertThat((Integer) seen.path("$.data.checkIn.place.viewerVisitCount")).isZero();
    }

    @Test
    void aPrivateAuthorsCheckInIsNotFoundForOthersAndItsPhotoCannotBeDownloaded_BR12_7_D054() {
        TestUser author = createSignedInUser();
        TestUser other = createSignedInUser();
        Map<String, Object> input = input(placeIstanbul());
        input.put("mediaIds", List.of(idOf(uploadJpeg(token(author))).toString()));
        UUID checkIn = createOk(author, input);
        String url = checkIn(author, checkIn).path("$.data.checkIn.photos[0].url");
        assertThat(download(token(other), url).status()).as("public author").isEqualTo(200);

        makePrivate(author);

        assertThat(checkIn(other, checkIn).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(checkIn(author, checkIn).value("$.errors")).isNull();
        assertThat(download(token(other), url).status()).isEqualTo(404);
        assertThat(download(token(author), url).status()).isEqualTo(200);
    }

    @Test
    void unknownMalformedSuspendedAndForeignIdsAreHandled_API7() {
        TestUser author = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID checkIn = createOk(author, placeIstanbul());

        assertThat(checkIn(other, UUID.randomUUID()).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(graphql("{ checkIn(id: \"junk\") { id } }", token(other)).errorCode()).isEqualTo("VALIDATION_FAILED");

        jdbc.update("UPDATE user_account SET suspended_at = ? WHERE id = ?",
                java.sql.Timestamp.from(clock.instant()), author.id());
        assertThat(checkIn(other, checkIn).errorCode()).as("a suspended author is invisible (BR-12.10)").isEqualTo("NOT_FOUND");
    }

    // ---- userCheckIns -------------------------------------------------------------------------------

    @Test
    void theJournalIsNewestFirstWithStableCursorsAcrossPages_API4() {
        TestUser user = createSignedInUser();
        TestUser viewer = createSignedInUser();
        List<UUID> created = new ArrayList<>();
        // Seven check-ins; three of them at the very same instant, so the id breaks the tie.
        for (int i = 0; i < 7; i++) {
            UUID place = place("P" + i + UUID.randomUUID(), ISTANBUL_LAT + i * 0.01, ISTANBUL_LNG);
            created.add(createOk(user, place));
            if (i != 2 && i != 3) {
                clock.advance(Duration.ofMinutes(1));
            }
        }
        List<UUID> expected = jdbc.queryForList("""
                SELECT id FROM checkin WHERE user_id = ? ORDER BY created_at DESC, id DESC""", UUID.class, user.id());
        assertThat(expected).hasSize(7).containsExactlyInAnyOrderElementsOf(created);

        List<String> collected = new ArrayList<>();
        String after = null;
        int pages = 0;
        boolean more = true;
        while (more) {
            GraphQlResponse page = userCheckIns(viewer, user.id(), null, 3, after);
            assertThat(page.value("$.errors")).as(page.body()).isNull();
            collected.addAll(ids(page, "userCheckIns"));
            more = page.path("$.data.userCheckIns.pageInfo.hasNextPage");
            after = page.path("$.data.userCheckIns.pageInfo.endCursor");
            assertThat(after).isNotNull();
            pages++;
            assertThat(pages).isLessThan(10);
            if (pages == 1) {
                // A newer check-in between two pages does not move the next page (the cursor is a position).
                clock.advance(Duration.ofMinutes(30));
                createOk(user, place("Late " + UUID.randomUUID(), ISTANBUL_LAT - 0.05, ISTANBUL_LNG));
            }
        }

        assertThat(pages).isEqualTo(3);
        assertThat(collected).containsExactlyElementsOf(expected.stream().map(UUID::toString).toList());
    }

    @Test
    void theLastPageHasNoNextPageAndAnEmptyJournalHasNoCursor_API4() {
        TestUser user = createSignedInUser();
        TestUser viewer = createSignedInUser();
        GraphQlResponse empty = userCheckIns(viewer, user.id(), null, null, null);
        assertThat(ids(empty, "userCheckIns")).isEmpty();
        assertThat((Boolean) empty.path("$.data.userCheckIns.pageInfo.hasNextPage")).isFalse();
        assertThat(empty.value("$.data.userCheckIns.pageInfo.endCursor")).isNull();

        UUID checkIn = createOk(user, placeIstanbul());
        GraphQlResponse exact = userCheckIns(viewer, user.id(), null, 1, null);

        assertThat(ids(exact, "userCheckIns")).containsExactly(checkIn.toString());
        assertThat((Boolean) exact.path("$.data.userCheckIns.pageInfo.hasNextPage")).isFalse();
        assertThat((String) exact.path("$.data.userCheckIns.pageInfo.endCursor"))
                .isEqualTo(exact.path("$.data.userCheckIns.edges[0].cursor"));
        GraphQlResponse after = userCheckIns(viewer, user.id(), null, 1, exact.path("$.data.userCheckIns.pageInfo.endCursor"));
        assertThat(ids(after, "userCheckIns")).isEmpty();
    }

    @Test
    void thePageSizeIsBoundedAndCursorsAreChecked_API4() {
        TestUser user = createSignedInUser();
        createOk(user, placeIstanbul());

        assertThat(userCheckIns(user, user.id(), null, 0, null).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(userCheckIns(user, user.id(), null, 51, null).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(userCheckIns(user, user.id(), null, 1, null).value("$.errors")).isNull();
        assertThat(userCheckIns(user, user.id(), null, 50, null).value("$.errors")).isNull();
        GraphQlResponse bad = userCheckIns(user, user.id(), null, 5, "not-a-cursor");
        assertThat(bad.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat((String) bad.path("$.errors[0].extensions.fields[0].field")).isEqualTo("after");
        assertThat(placeCheckIns(user, placeIstanbul(), 51, null).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(placeCheckIns(user, placeIstanbul(), 5, "AAAA").errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void theDefaultPageSizeIsTwenty_API4() {
        TestUser user = createSignedInUser();
        settings.set(Settings.CHECKIN_MAX_PER_HOUR, 100, null);
        settings.set(Settings.CHECKIN_MAX_PER_DAY, 100, null);
        UUID place = placeIstanbul();
        for (int i = 0; i < 21; i++) {
            createOk(user, place);
        }

        GraphQlResponse page = userCheckIns(user, user.id(), null, null, null);

        assertThat(ids(page, "userCheckIns")).hasSize(20);
        assertThat((Boolean) page.path("$.data.userCheckIns.pageInfo.hasNextPage")).isTrue();
    }

    @Test
    void thePlaceFilterListsOnlyTheVisitsAtThatPlace_MAP3() {
        TestUser user = createSignedInUser();
        TestUser viewer = createSignedInUser();
        UUID a = placeIstanbul();
        UUID b = placeNorth();
        UUID first = createOk(user, a);
        createOk(user, b);
        clock.advance(Duration.ofHours(13));
        UUID third = createOk(user, a);

        GraphQlResponse response = userCheckIns(viewer, user.id(), a, null, null);

        assertThat(ids(response, "userCheckIns")).containsExactly(third.toString(), first.toString());
        assertThat(userCheckIns(viewer, user.id(), UUID.randomUUID(), null, null).errorCode())
                .isEqualTo("PLACE_NOT_FOUND");
    }

    @Test
    void aPrivateUsersJournalIsEmptyForOthersAndStillTheirOwn_BR12_7() {
        TestUser user = createSignedInUser();
        TestUser viewer = createSignedInUser();
        UUID checkIn = createOk(user, placeIstanbul());
        makePrivate(user);

        GraphQlResponse hidden = userCheckIns(viewer, user.id(), null, null, null);

        assertThat(hidden.value("$.errors")).as(hidden.body()).isNull();
        assertThat(ids(hidden, "userCheckIns")).isEmpty();
        assertThat((Boolean) hidden.path("$.data.userCheckIns.pageInfo.hasNextPage")).isFalse();
        assertThat((Boolean) graphql("query($id: ID!) { user(id: $id) { isContentHidden } }",
                Map.of("id", user.id().toString()), token(viewer)).path("$.data.user.isContentHidden")).isTrue();
        assertThat(ids(userCheckIns(user, user.id(), null, null, null), "userCheckIns")).containsExactly(checkIn.toString());
    }

    @Test
    void anUnknownOrSuspendedUsersJournalIsNotFound_API7() {
        TestUser user = createSignedInUser();
        TestUser viewer = createSignedInUser();
        createOk(user, placeIstanbul());

        assertThat(userCheckIns(viewer, UUID.randomUUID(), null, null, null).errorCode()).isEqualTo("NOT_FOUND");
        jdbc.update("UPDATE user_account SET suspended_at = ? WHERE id = ?",
                java.sql.Timestamp.from(clock.instant()), user.id());
        assertThat(userCheckIns(viewer, user.id(), null, null, null).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(graphql("{ userCheckIns(userId: \"junk\") { edges { cursor } } }", token(viewer)).errorCode())
                .isEqualTo("VALIDATION_FAILED");
    }

    // ---- placeCheckIns ------------------------------------------------------------------------------

    @Test
    void aPlaceListsTheViewersOwnAndVisibleCheckInsOnly_BR13_3() {
        UUID place = placeIstanbul();
        TestUser viewer = createSignedInUser();
        TestUser publicUser = createSignedInUser();
        TestUser privateUser = createSignedInUser();
        TestUser suspended = createSignedInUser();
        UUID own = createOk(viewer, place);
        UUID visible = createOk(publicUser, place);
        createOk(privateUser, place);
        createOk(suspended, place);
        makePrivate(privateUser);
        jdbc.update("UPDATE user_account SET suspended_at = ? WHERE id = ?",
                java.sql.Timestamp.from(clock.instant()), suspended.id());

        GraphQlResponse response = placeCheckIns(viewer, place, null, null);

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat(ids(response, "placeCheckIns")).containsExactlyInAnyOrder(own.toString(), visible.toString());
        // The private user still sees their own.
        assertThat(ids(placeCheckIns(privateUser, place, null, null), "placeCheckIns")).hasSize(3);
        assertThat(placeCheckIns(viewer, UUID.randomUUID(), null, null).errorCode()).isEqualTo("PLACE_NOT_FOUND");
    }

    @Test
    void pagesAreFilledAcrossHiddenCheckIns_BR13_3() {
        UUID place = placeIstanbul();
        TestUser viewer = createSignedInUser();
        TestUser hidden = createSignedInUser();
        settings.set(Settings.CHECKIN_MAX_PER_HOUR, 100, null);
        settings.set(Settings.CHECKIN_MAX_PER_DAY, 100, null);
        makePrivate(hidden);
        List<String> visible = new ArrayList<>();
        // Newest first: the list is v4 h h h v3 h h h v2 ... so every page of two spans hidden rows.
        for (int i = 0; i < 5; i++) {
            for (int j = 0; j < 3; j++) {
                createOk(hidden, place);
                clock.advance(Duration.ofSeconds(1));
            }
            visible.add(0, createOk(viewer, place).toString());
            clock.advance(Duration.ofSeconds(1));
        }

        List<String> collected = new ArrayList<>();
        String after = null;
        boolean more = true;
        int pages = 0;
        while (more) {
            GraphQlResponse page = placeCheckIns(viewer, place, 2, after);
            collected.addAll(ids(page, "placeCheckIns"));
            more = page.path("$.data.placeCheckIns.pageInfo.hasNextPage");
            after = page.path("$.data.placeCheckIns.pageInfo.endCursor");
            assertThat(++pages).isLessThan(10);
        }

        assertThat(collected).containsExactlyElementsOf(visible);
        assertThat(pages).isEqualTo(3);
    }

    @Test
    void aPlaceWithOnlyHiddenCheckInsIsAnEmptyListWithoutAnError_BR13_3() {
        UUID place = placeIstanbul();
        TestUser viewer = createSignedInUser();
        TestUser hidden = createSignedInUser();
        createOk(hidden, place);
        makePrivate(hidden);

        GraphQlResponse response = placeCheckIns(viewer, place, null, null);

        assertThat(ids(response, "placeCheckIns")).isEmpty();
        assertThat((Boolean) response.path("$.data.placeCheckIns.pageInfo.hasNextPage")).isFalse();
    }

    @Test
    void placeAggregatesAreNotUserContent_BR13_5() {
        UUID place = placeIstanbul();
        TestUser viewer = createSignedInUser();
        TestUser hidden = createSignedInUser();
        createOk(hidden, place);
        makePrivate(hidden);

        // The place itself is readable and the viewer's own visit count is 0: no leak of someone else's visit.
        GraphQlResponse detail = graphql("query($id: ID!) { place(id: $id) { viewerVisitCount } }",
                Map.of("id", place.toString()), token(viewer));
        assertThat((Integer) detail.path("$.data.place.viewerVisitCount")).isZero();
    }

    // ---- cursor range and the scan cap -------------------------------------------------------------------

    private static String cursorOf(long micros) {
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("c1|" + micros + "|" + UUID.randomUUID()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    @Test
    void aCursorWithAnExtremeTimeIsValidationFailedOnBothLists_API4() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        createOk(user, place);

        for (long micros : new long[] {Long.MIN_VALUE, -1L, 253_402_300_800_000_000L, Long.MAX_VALUE}) {
            GraphQlResponse journal = userCheckIns(user, user.id(), null, 5, cursorOf(micros));
            assertThat(journal.errorCode()).as("userCheckIns " + micros).isEqualTo("VALIDATION_FAILED");
            assertThat((String) journal.path("$.errors[0].extensions.fields[0].field")).isEqualTo("after");
            assertThat(placeCheckIns(user, place, 5, cursorOf(micros)).errorCode()).as("placeCheckIns " + micros)
                    .isEqualTo("VALIDATION_FAILED");
        }
        assertThat(userCheckIns(user, user.id(), null, 5, cursorOf(0L)).value("$.errors")).isNull();
        assertThat(placeCheckIns(user, place, 5, cursorOf(253_402_300_799_999_999L)).value("$.errors")).isNull();
    }

    @Autowired
    CheckInQueries queries;

    @Test
    void theScanCapReturnsWhatItHasAndAContinuationCursorReachesTheRest_BR13_3() {
        UUID place = placeIstanbul();
        TestUser viewer = createSignedInUser();
        TestUser hidden = createSignedInUser();
        settings.set(Settings.CHECKIN_MAX_PER_HOUR, 100, null);
        settings.set(Settings.CHECKIN_MAX_PER_DAY, 100, null);
        makePrivate(hidden);
        // Newest first: six hidden check-ins, then the viewer's two.
        UUID older = createOk(viewer, place);
        clock.advance(Duration.ofSeconds(1));
        UUID old = createOk(viewer, place);
        for (int i = 0; i < 6; i++) {
            clock.advance(Duration.ofSeconds(1));
            createOk(hidden, place);
        }
        queries.setScanBounds(2, 4);
        try {
            GraphQlResponse first = placeCheckIns(viewer, place, 2, null);

            assertThat(first.value("$.errors")).as(first.body()).isNull();
            assertThat(ids(first, "placeCheckIns")).isEmpty();
            assertThat((Boolean) first.path("$.data.placeCheckIns.pageInfo.hasNextPage")).isTrue();
            String cursor = first.path("$.data.placeCheckIns.pageInfo.endCursor");
            assertThat(cursor).isNotNull();

            GraphQlResponse second = placeCheckIns(viewer, place, 2, cursor);

            assertThat(ids(second, "placeCheckIns")).containsExactly(old.toString(), older.toString());
            assertThat((Boolean) second.path("$.data.placeCheckIns.pageInfo.hasNextPage")).isFalse();
        } finally {
            queries.setScanBounds(CheckInQueries.DEFAULT_MIN_BATCH, CheckInQueries.DEFAULT_MAX_SCANNED_ROWS);
        }
    }
}
