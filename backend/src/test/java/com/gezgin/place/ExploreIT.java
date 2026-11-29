package com.gezgin.place;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.settings.Settings;
import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Explore (BR-19.4, PRD section 10): the nearby, popular and badge-place sections, their previews and "see all" pages.
 * Popular means the most scoring-eligible, not deleted check-ins of the last 30 days, counted as an aggregate for every
 * account that is not suspended.
 */
class ExploreIT extends PlaceTestBase {

    /** An empty spot in central Turkey: no seeded landmark is near. */
    private static final double LAT = 39.0;
    private static final double LNG = 33.0;

    private static final String ENTRY = "distanceMeters recentCheckInCount place { id name grantsBadge category { code } }";

    // ---- fixtures ----------------------------------------------------------------------------------

    private void suspend(TestUser user) {
        jdbc.update("UPDATE user_account SET suspended_at = now() WHERE id = ?", user.id());
    }

    private void makePrivate(TestUser user) {
        jdbc.update("UPDATE user_profile SET is_private = true WHERE user_id = ?", user.id());
    }

    private void arrangeBlock(TestUser blocker, TestUser blocked) {
        jdbc.update("INSERT INTO user_block (blocker_id, blocked_id, created_at) VALUES (?, ?, now())",
                blocker.id(), blocked.id());
    }

    private void checkIns(TestUser user, UUID place, int count, Instant at, boolean eligible, boolean deleted) {
        for (int i = 0; i < count; i++) {
            jdbc.update("""
                    INSERT INTO checkin (id, user_id, place_id, client_request_id, device_lat, device_lng,
                                         device_accuracy_m, device_mocked, distance_m, scoring_eligible, ineligible_reason,
                                         created_at, deleted_at)
                    VALUES (?, ?, ?, ?, 0, 0, 5, false, 0, ?, ?, ?, ?)""",
                    UUID.randomUUID(), user.id(), place, UUID.randomUUID(), eligible,
                    eligible ? null : "SAME_PLACE_COOLDOWN", OffsetDateTime.ofInstant(at, ZoneOffset.UTC),
                    deleted ? OffsetDateTime.ofInstant(at, ZoneOffset.UTC) : null);
        }
    }

    private void checkIns(TestUser user, UUID place, int count) {
        checkIns(user, place, count, clock.instant().minus(Duration.ofDays(1)), true, false);
    }

    private GraphQlResponse sections(TestUser viewer, Double lat, Double lng) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("p", lat == null ? null : Map.of("latitude", lat, "longitude", lng));
        return graphql("""
                query($p: PositionInput) { exploreSections(position: $p) { kind hasMore places { %s } } }""".formatted(ENTRY),
                variables, viewer.accessToken());
    }

    private GraphQlResponse section(TestUser viewer, String kind, Double lat, Double lng, Integer first, String after) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("kind", kind);
        variables.put("p", lat == null ? null : Map.of("latitude", lat, "longitude", lng));
        variables.put("first", first);
        variables.put("after", after);
        return graphql("""
                query($kind: ExploreSectionKind!, $p: PositionInput, $first: Int, $after: String) {
                  exploreSection(kind: $kind, position: $p, first: $first, after: $after) {
                    edges { cursor node { %s } } pageInfo { hasNextPage endCursor } } }""".formatted(ENTRY),
                variables, viewer.accessToken());
    }

    private static List<String> names(GraphQlResponse response, String path) {
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        return response.path(path);
    }

    private List<String> sectionNames(TestUser viewer, String kind, Double lat, Double lng) {
        return names(section(viewer, kind, lat, lng, 50, null), "$.data.exploreSection.edges[*].node.place.name");
    }

    /** The preview of one kind in an {@code exploreSections} answer. */
    private static List<String> previewNames(GraphQlResponse response, String kind) {
        List<String> kinds = response.path("$.data.exploreSections[*].kind");
        int index = kinds.indexOf(kind);
        assertThat(index).as("section %s in %s", kind, kinds).isGreaterThanOrEqualTo(0);
        return response.path("$.data.exploreSections[%d].places[*].place.name".formatted(index));
    }

    // ---- popular -----------------------------------------------------------------------------------

    @Test
    void popularPlacesAreOrderedByRecentScoringEligibleCheckInsThenNameThenId_BR_19_4() {
        TestUser viewer = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID alpha = insertPlace("Pop Alpha", LAT, LNG);
        UUID bravo = insertPlace("Pop Bravo", LAT + 0.1, LNG);
        UUID charlie = insertPlace("Pop Charlie", LAT + 0.2, LNG);
        UUID delta = insertPlace("Pop Delta", LAT + 0.3, LNG);
        insertPlace("Pop Echo", LAT + 0.4, LNG);               // no check-in at all
        checkIns(other, charlie, 3);
        checkIns(other, alpha, 3);
        checkIns(other, bravo, 5);
        checkIns(viewer, delta, 1);

        GraphQlResponse response = section(viewer, "POPULAR", null, null, 50, null);

        assertThat(names(response, "$.data.exploreSection.edges[*].node.place.name"))
                .containsExactly("Pop Bravo", "Pop Alpha", "Pop Charlie", "Pop Delta");
        assertThat(this.<Integer>counts(response)).containsExactly(5, 3, 3, 1);
    }

    private <T> List<T> counts(GraphQlResponse response) {
        return response.path("$.data.exploreSection.edges[*].node.recentCheckInCount");
    }

    @Test
    void onlyScoringEligibleNotDeletedCheckInsOfTheLastThirtyDaysOfActiveAccountsCount_BR_19_4() {
        TestUser viewer = createSignedInUser();
        TestUser author = createSignedInUser();
        TestUser suspended = createSignedInUser();
        suspend(suspended);
        Instant now = clock.instant();
        UUID counted = insertPlace("Count Me", LAT, LNG);
        UUID old = insertPlace("Too Old", LAT + 0.1, LNG);
        UUID deleted = insertPlace("Deleted Only", LAT + 0.2, LNG);
        UUID cooldown = insertPlace("Cooldown Only", LAT + 0.3, LNG);
        UUID banned = insertPlace("Suspended Only", LAT + 0.4, LNG);
        UUID edge = insertPlace("Edge Of Window", LAT + 0.5, LNG);
        checkIns(author, counted, 2, now.minus(Duration.ofDays(2)), true, false);
        checkIns(author, counted, 1, now.minus(Duration.ofDays(2)), true, true);    // deleted: not counted
        checkIns(author, counted, 1, now.minus(Duration.ofDays(2)), false, false);  // inside a cooldown: not counted
        checkIns(author, old, 4, now.minus(Duration.ofDays(30)).minusSeconds(1), true, false);
        checkIns(author, deleted, 2, now.minus(Duration.ofDays(1)), true, true);
        checkIns(author, cooldown, 2, now.minus(Duration.ofDays(1)), false, false);
        checkIns(suspended, banned, 3, now.minus(Duration.ofDays(1)), true, false);
        checkIns(author, edge, 1, now.minus(Duration.ofDays(30)), true, false);      // exactly 30 days: counted

        GraphQlResponse response = section(viewer, "POPULAR", null, null, 50, null);

        assertThat(names(response, "$.data.exploreSection.edges[*].node.place.name"))
                .containsExactly("Count Me", "Edge Of Window");
        assertThat(this.<Integer>counts(response)).containsExactly(2, 1);
    }

    @Test
    void checkInsOfPrivateAndBlockedUsersCountAsAnAggregateAndRevealNoIdentity_BR_13_5() {
        TestUser viewer = createSignedInUser();
        TestUser hidden = createSignedInUser();
        makePrivate(hidden);
        arrangeBlock(hidden, viewer);
        UUID place = insertPlace("Aggregate Only", LAT, LNG);
        checkIns(hidden, place, 2);

        GraphQlResponse response = section(viewer, "POPULAR", null, null, 50, null);

        // A count for everybody, however the viewer relates to the author; nothing says who checked in.
        assertThat(this.<Integer>counts(response)).containsExactly(2);
        assertThat(response.body()).doesNotContain(hidden.id().toString());
        assertThat(sectionNames(hidden, "POPULAR", null, null)).containsExactly("Aggregate Only");
    }

    @Test
    void theCountsFollowTheClockNotAStoredCounter() {
        TestUser viewer = createSignedInUser();
        UUID place = insertPlace("Fading Fame", LAT, LNG);
        checkIns(viewer, place, 2, clock.instant().minus(Duration.ofDays(29)), true, false);
        assertThat(sectionNames(viewer, "POPULAR", null, null)).containsExactly("Fading Fame");

        clock.advance(Duration.ofDays(2));

        assertThat(sectionNames(freshViewer(viewer), "POPULAR", null, null)).isEmpty();
    }

    private TestUser freshViewer(TestUser user) {
        return new TestUser(user.id(), user.sessionId(), signedToken(TEST_TOKEN_SECRET, "gezgin", user.id(),
                user.sessionId(), "USER", clock.instant().plus(Duration.ofMinutes(15))));
    }

    // ---- sections and previews ---------------------------------------------------------------------

    @Test
    void withoutAPositionNearbyIsAbsentAndDistancesAreNull_BR_19_4() {
        TestUser viewer = createSignedInUser();
        UUID place = insertPlace("Somewhere", LAT, LNG);
        checkIns(viewer, place, 1);

        GraphQlResponse response = sections(viewer, null, null);

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat((List<String>) response.path("$.data.exploreSections[*].kind")).containsExactly("POPULAR", "BADGE_PLACES");
        assertThat((List<Object>) response.path("$.data.exploreSections[*].places[*].distanceMeters"))
                .allMatch(java.util.Objects::isNull);
    }

    @Test
    void withAPositionTheSectionsAreNearbyPopularBadgePlacesWithDistances_BR_19_4() {
        TestUser viewer = createSignedInUser();
        insertPlace("Close By", LAT + 0.001, LNG);
        UUID far = insertPlace("Far Away", LAT + 1.0, LNG);
        checkIns(viewer, far, 1);

        GraphQlResponse response = sections(viewer, LAT, LNG);

        assertThat((List<String>) response.path("$.data.exploreSections[*].kind"))
                .containsExactly("NEARBY", "POPULAR", "BADGE_PLACES");
        assertThat(previewNames(response, "NEARBY")).containsExactly("Close By");
        assertThat(previewNames(response, "POPULAR")).containsExactly("Far Away");
        int meters = response.path("$.data.exploreSections[0].places[0].distanceMeters");
        assertThat(meters).isBetween(110, 113);
        // Distances are filled in for every section when the request has a position.
        int farMeters = response.path("$.data.exploreSections[1].places[0].distanceMeters");
        assertThat(farMeters).isBetween(110_000, 112_000);
    }

    @Test
    void aPositionFarFromEveryPlaceGivesAnEmptyNearbySectionNotAnError_BR_19_4() {
        TestUser viewer = createSignedInUser();
        insertPlace("Lonely", LAT, LNG);

        GraphQlResponse response = sections(viewer, -30.0, 120.0);

        assertThat(response.value("$.errors")).isNull();
        assertThat(previewNames(response, "NEARBY")).isEmpty();
        assertThat((Boolean) response.path("$.data.exploreSections[0].hasMore")).isFalse();
    }

    @Test
    void thePreviewIsTheFirstPlacesOfSeeAllAndItsSizeComesFromTheSetting_BR_19_4() {
        TestUser viewer = createSignedInUser();
        List<String> expected = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            UUID place = insertPlace("Hot %02d".formatted(i), LAT + i * 0.01, LNG);
            checkIns(viewer, place, 20 - i);
            expected.add("Hot %02d".formatted(i));
        }

        // The default is the maximum, 10: twelve places mean a preview of ten and more behind it.
        GraphQlResponse byDefault = sections(viewer, null, null);
        assertThat(previewNames(byDefault, "POPULAR")).containsExactlyElementsOf(expected.subList(0, 10));
        assertThat((Boolean) byDefault.path("$.data.exploreSections[0].hasMore")).isTrue();

        settings.set(Settings.EXPLORE_PREVIEW_SIZE, 3, null);
        GraphQlResponse three = sections(viewer, null, null);
        assertThat(previewNames(three, "POPULAR")).containsExactlyElementsOf(expected.subList(0, 3));
        assertThat((Boolean) three.path("$.data.exploreSections[0].hasMore")).isTrue();

        // Never above 10 and never below 1, whatever is stored.
        settings.set(Settings.EXPLORE_PREVIEW_SIZE, 50, null);
        assertThat(previewNames(sections(viewer, null, null), "POPULAR")).hasSize(10);
        settings.set(Settings.EXPLORE_PREVIEW_SIZE, 0, null);
        assertThat(previewNames(sections(viewer, null, null), "POPULAR")).hasSize(1);

        // hasMore is false when the preview shows everything.
        settings.set(Settings.EXPLORE_PREVIEW_SIZE, 10, null);
        jdbc.update("DELETE FROM checkin WHERE place_id IN (SELECT id FROM place WHERE name IN ('Hot 10', 'Hot 11'))");
        GraphQlResponse ten = sections(viewer, null, null);
        assertThat(previewNames(ten, "POPULAR")).hasSize(10);
        assertThat((Boolean) ten.path("$.data.exploreSections[0].hasMore")).isFalse();
    }

    @Test
    void seeAllPagesAreExactAndContinueWhereThePreviousEnded_BR_19_6() {
        TestUser viewer = createSignedInUser();
        List<String> expected = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            UUID place = insertPlace("Pg %d".formatted(i), LAT + i * 0.01, LNG);
            checkIns(viewer, place, i < 3 ? 5 : 1);       // three with 5, four tied with 1 (ordered by name)
            expected.add("Pg %d".formatted(i));
        }

        List<String> seen = new ArrayList<>();
        List<Integer> sizes = new ArrayList<>();
        String after = null;
        boolean more;
        do {
            GraphQlResponse page = section(viewer, "POPULAR", null, null, 3, after);
            List<String> names = names(page, "$.data.exploreSection.edges[*].node.place.name");
            sizes.add(names.size());
            seen.addAll(names);
            more = (Boolean) page.path("$.data.exploreSection.pageInfo.hasNextPage");
            after = page.path("$.data.exploreSection.pageInfo.endCursor");
        } while (more);

        assertThat(seen).containsExactlyElementsOf(expected);
        assertThat(sizes).containsExactly(3, 3, 1);
    }

    @Test
    void thePositionAndThePageArgumentsAreValidated() {
        TestUser viewer = createSignedInUser();

        GraphQlResponse noPosition = section(viewer, "NEARBY", null, null, 10, null);
        assertThat(noPosition.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat((String) noPosition.path("$.errors[0].extensions.fields[0].field")).isEqualTo("position");
        assertThat((String) noPosition.path("$.errors[0].extensions.fields[0].rule")).isEqualTo("Required");

        assertThat(section(viewer, "POPULAR", 91.0, 0.0, 10, null).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(sections(viewer, 0.0, 181.0).errorCode()).isEqualTo("VALIDATION_FAILED");
        for (int first : new int[] {0, 51}) {
            assertThat(section(viewer, "POPULAR", null, null, first, null).errorCode()).isEqualTo("VALIDATION_FAILED");
        }
        String wrongTie = Base64.getUrlEncoder().withoutPadding().encodeToString("r1|0|eA|eQ".getBytes());
        for (String cursor : new String[] {"x", "!!!", wrongTie}) {
            GraphQlResponse response = section(viewer, "POPULAR", null, null, 10, cursor);
            assertThat(response.errorCode()).as(cursor).isEqualTo("VALIDATION_FAILED");
            assertThat((String) response.path("$.errors[0].extensions.fields[0].field")).isEqualTo("after");
        }
    }

    @Test
    void seeAllIsRateLimitedPerUser() {
        TestUser viewer = createSignedInUser();
        for (int i = 0; i < 60; i++) {
            assertThat(section(viewer, "POPULAR", null, null, 1, null).errorCodeOrNull()).as("request %d", i).isNull();
        }

        GraphQlResponse limited = section(viewer, "POPULAR", null, null, 1, null);

        assertThat(limited.errorCode()).isEqualTo("RATE_LIMITED");
        assertThat((Number) limited.path("$.errors[0].extensions.retryAfterSeconds")).isNotNull();
    }

    // ---- nearby ------------------------------------------------------------------------------------

    @Test
    void nearbyListsPlacesInsideTheRadiusNearestFirstWithRoundedUpDistances_BR_19_4() {
        TestUser viewer = createSignedInUser();
        insertPlace("N Three", LAT + 0.0030, LNG);        // about 333 m
        insertPlace("N One", LAT + 0.0010, LNG);          // about 111 m
        insertPlace("N Two", LAT, LNG + 0.0020);          // about 172 m
        insertPlace("N Outside", LAT + 0.0200, LNG);      // about 2.2 km, outside the 1000 m default

        GraphQlResponse response = section(viewer, "NEARBY", LAT, LNG, 50, null);

        assertThat(names(response, "$.data.exploreSection.edges[*].node.place.name"))
                .containsExactly("N One", "N Two", "N Three");
        List<Integer> meters = response.path("$.data.exploreSection.edges[*].node.distanceMeters");
        assertThat(meters).isSorted();
        assertThat(meters.get(0)).isBetween(110, 113);
        // The radius is the runtime setting.
        settings.set(Settings.PLACES_NEARBY_RADIUS_METERS, 200, null);
        assertThat(sectionNames(viewer, "NEARBY", LAT, LNG)).containsExactly("N One", "N Two");
    }

    @Test
    void nearbyPagesFollowTheSameOrder_BR_19_6() {
        TestUser viewer = createSignedInUser();
        for (int i = 1; i <= 5; i++) {
            insertPlace("Ring %d".formatted(i), LAT + i * 0.001, LNG);
        }

        GraphQlResponse first = section(viewer, "NEARBY", LAT, LNG, 2, null);
        String after = first.path("$.data.exploreSection.pageInfo.endCursor");
        GraphQlResponse second = section(viewer, "NEARBY", LAT, LNG, 2, after);
        String after2 = second.path("$.data.exploreSection.pageInfo.endCursor");
        GraphQlResponse third = section(viewer, "NEARBY", LAT, LNG, 2, after2);

        assertThat(names(first, "$.data.exploreSection.edges[*].node.place.name")).containsExactly("Ring 1", "Ring 2");
        assertThat(names(second, "$.data.exploreSection.edges[*].node.place.name")).containsExactly("Ring 3", "Ring 4");
        assertThat(names(third, "$.data.exploreSection.edges[*].node.place.name")).containsExactly("Ring 5");
        assertThat((Boolean) first.path("$.data.exploreSection.pageInfo.hasNextPage")).isTrue();
        assertThat((Boolean) third.path("$.data.exploreSection.pageInfo.hasNextPage")).isFalse();
    }

    @Test
    void stalePlacesOfAProviderAreNotServedByExplore_BR_18_3() {
        TestUser viewer = createSignedInUser();
        UUID stale = insertPlace("GOOGLE", "stale-ref", "Stale Spot", null, LAT, LNG, "OTHER",
                clock.instant().minus(Duration.ofDays(40)));
        checkIns(viewer, stale, 3);
        UUID fresh = insertPlace("Fresh Spot", LAT + 0.001, LNG);
        checkIns(viewer, fresh, 1);

        assertThat(sectionNames(viewer, "POPULAR", null, null)).containsExactly("Fresh Spot");
        assertThat(sectionNames(viewer, "NEARBY", LAT, LNG)).containsExactly("Fresh Spot");
    }

    // ---- badge places ------------------------------------------------------------------------------

    @Test
    void badgePlacesAreThePlacesInsideALandmarkZoneAndAgreeWithGrantsBadge_BR_19_4() {
        TestUser viewer = createSignedInUser();
        // Anitkabir (zone 600 m): one place about 110 m away, one about 3 km away.
        insertPlace("Zone Cafe", 39.9260, 32.8369);
        insertPlace("Outside Cafe", 39.9520, 32.8369);

        GraphQlResponse response = section(viewer, "BADGE_PLACES", null, null, 50, null);
        List<String> names = names(response, "$.data.exploreSection.edges[*].node.place.name");

        assertThat(names).contains("Zone Cafe", "Anıtkabir", "Ayasofya").doesNotContain("Outside Cafe");
        // The 25 seeded landmarks are inside their own zones, and so is the cafe.
        assertThat(names).hasSize(26);
        assertThat((List<Boolean>) response.path("$.data.exploreSection.edges[*].node.place.grantsBadge")).containsOnly(true);
        // Every place that reports grantsBadge is in the list, every other one is not.
        GraphQlResponse outside = graphql("{ searchPlaces(text: \"Outside Cafe\") { place { grantsBadge } } }",
                viewer.accessToken());
        assertThat((Boolean) outside.path("$.data.searchPlaces[0].place.grantsBadge")).isFalse();
    }

    @Test
    void badgePlacesAreOrderedNearestFirstWithAPositionOtherwiseByRecentPopularityThenName_BR_19_4() {
        TestUser viewer = createSignedInUser();
        UUID cafe = insertPlace("Zone Cafe", 39.9260, 32.8369);
        checkIns(viewer, cafe, 4);
        UUID anitkabir = seededPlaceId("LM_ANITKABIR");
        checkIns(viewer, anitkabir, 2);

        List<String> byPopularity = sectionNames(viewer, "BADGE_PLACES", null, null);
        List<String> nearest = sectionNames(viewer, "BADGE_PLACES", 39.9250, 32.8369);

        assertThat(byPopularity.subList(0, 2)).containsExactly("Zone Cafe", "Anıtkabir");
        // The rest have no recent check-in and follow by folded name, then id, as the database orders them.
        List<String> rest = jdbc.queryForList("""
                SELECT name FROM place WHERE provider = 'SEED' AND external_id LIKE 'LM\\_%' AND id <> ?
                ORDER BY name_normalized, id""", String.class, anitkabir);
        assertThat(byPopularity.subList(2, byPopularity.size())).containsExactlyElementsOf(rest);
        assertThat(nearest.subList(0, 2)).containsExactly("Anıtkabir", "Zone Cafe");
        GraphQlResponse located = section(viewer, "BADGE_PLACES", 39.9250, 32.8369, 3, null);
        List<Integer> meters = located.path("$.data.exploreSection.edges[*].node.distanceMeters");
        assertThat(meters.get(0)).isLessThanOrEqualTo(1);
        assertThat(meters).isSorted();
    }

    @Test
    void theSqlZoneRuleAgreesWithTheJavaRuleOnAGridAroundALandmark_D_057() {
        TestUser viewer = createSignedInUser();
        List<String> inZone = new ArrayList<>();
        List<String> outOfZone = new ArrayList<>();
        for (int i = -8; i <= 8; i++) {
            // Latitude steps of about 100 m around Anitkabir; the zone radius is 600 m.
            String name = "Grid %02d".formatted(i + 8);
            double lat = 39.925 + i * 0.0009;
            insertPlace(name, lat, 32.8369);
            GraphQlResponse detail = graphql("{ searchPlaces(text: \"%s\") { place { name grantsBadge } } }".formatted(name),
                    viewer.accessToken());
            ((Boolean) detail.path("$.data.searchPlaces[0].place.grantsBadge") ? inZone : outOfZone).add(name);
        }
        assertThat(inZone).isNotEmpty();
        assertThat(outOfZone).isNotEmpty();

        List<String> listed = sectionNames(viewer, "BADGE_PLACES", null, null);

        assertThat(listed).filteredOn(name -> name.startsWith("Grid ")).containsExactlyInAnyOrderElementsOf(inZone);
    }
}
