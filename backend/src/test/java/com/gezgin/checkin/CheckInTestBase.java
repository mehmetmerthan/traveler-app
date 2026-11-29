package com.gezgin.checkin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.geo.GeoDistance;
import com.gezgin.common.text.TextFolding;
import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.MediaTestBase;
import com.gezgin.testsupport.RecordingCheckInEvents;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

/** Documents and fixtures shared by the check-in integration tests. */
abstract class CheckInTestBase extends MediaTestBase {

    /** Two places 1.1 km apart in Istanbul (province 34), a place in Ankara (06) and one in Berlin. */
    static final double ISTANBUL_LAT = 41.0000;
    static final double ISTANBUL_LNG = 29.0000;
    static final double ANKARA_LAT = 39.9334;
    static final double ANKARA_LNG = 32.8597;
    static final double BERLIN_LAT = 52.5200;
    static final double BERLIN_LNG = 13.4050;

    static final String CHECK_IN_FIELDS = """
            id caption photos { id url thumbnailUrl width height } createdAt editedAt viewerCanEdit viewerCanDelete
            author { id username checkInsCount isContentHidden viewerRelationship }
            place { id name viewerVisitCount viewerFirstVisitAt viewerLastVisitAt }""";

    static final String RESULT_FIELDS = """
            checkIn { %s } isReplay scoringEligible nonScoringReason points { lines { reason amount } total }
            newBadges { id } completedChallenges { id } challengeProgress { id }
            user { id checkInsCount uniquePlacesCount totalPoints }""".formatted(CHECK_IN_FIELDS);

    @Autowired
    RecordingCheckInEvents events;

    @BeforeEach
    void resetEvents() {
        events.reset();
    }

    // ---- fixtures ---------------------------------------------------------------------------------

    UUID place(String name, double lat, double lng) {
        return place(name, lat, lng, "TR", "Istanbul", "34", null);
    }

    UUID place(String name, double lat, double lng, String country, String adminArea, String province,
            Integer radiusOverride) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO place (id, provider, external_id, name, name_normalized, search_text, category_code, latitude,
                                   longitude, admin_area, province_code, country_code, checkin_radius_m, last_synced_at,
                                   created_at)
                VALUES (?, 'GOOGLE', ?, ?, ?, ?, 'OTHER', ?, ?, ?, ?, ?, ?, ?, ?)""",
                id, "ref-" + id, name, TextFolding.fold(name), TextFolding.fold(name), lat, lng, adminArea, province,
                country, radiusOverride, OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC),
                OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC));
        return id;
    }

    /** A place 1.1 km north of the Istanbul place, same province. */
    UUID placeNorth() {
        return place("North " + UUID.randomUUID(), ISTANBUL_LAT + 0.01, ISTANBUL_LNG);
    }

    UUID placeIstanbul() {
        return place("Istanbul " + UUID.randomUUID(), ISTANBUL_LAT, ISTANBUL_LNG);
    }

    UUID placeAnkara() {
        return place("Ankara " + UUID.randomUUID(), ANKARA_LAT, ANKARA_LNG, "TR", "Ankara", "06", null);
    }

    UUID placeBerlin() {
        return place("Berlin " + UUID.randomUUID(), BERLIN_LAT, BERLIN_LNG, "DE", "Berlin", null, null);
    }

    double[] positionOf(UUID placeId) {
        return jdbc.queryForObject("SELECT latitude, longitude FROM place WHERE id = ?",
                (rs, n) -> new double[] {rs.getDouble(1), rs.getDouble(2)}, placeId);
    }

    /** A signed-in user whose token is valid at the current test-clock time. */
    String token(TestUser user) {
        return freshToken(user);
    }

    // ---- requests ---------------------------------------------------------------------------------

    /** The create input at the place itself with a good accuracy; callers override single entries. */
    Map<String, Object> input(UUID placeId) {
        double[] at = positionOf(placeId);
        Map<String, Object> input = new HashMap<>();
        input.put("clientRequestId", UUID.randomUUID().toString());
        input.put("placeId", placeId.toString());
        input.put("position", position(at[0], at[1], 10.0, false));
        input.put("mediaIds", List.of());
        return input;
    }

    static Map<String, Object> position(double lat, double lng, Double accuracy, boolean mocked) {
        Map<String, Object> position = new HashMap<>();
        position.put("latitude", lat);
        position.put("longitude", lng);
        position.put("accuracyMeters", accuracy);
        position.put("isMocked", mocked);
        return position;
    }

    GraphQlResponse create(TestUser user, Map<String, Object> input) {
        return graphql("mutation($input: CreateCheckInInput!) { createCheckIn(input: $input) { " + RESULT_FIELDS + " } }",
                Map.of("input", input), token(user));
    }

    /** Creates a check-in that must succeed and returns its id. */
    UUID createOk(TestUser user, Map<String, Object> input) {
        GraphQlResponse response = create(user, input);
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        return UUID.fromString(response.path("$.data.createCheckIn.checkIn.id"));
    }

    UUID createOk(TestUser user, UUID placeId) {
        return createOk(user, input(placeId));
    }

    GraphQlResponse update(TestUser user, Map<String, Object> input) {
        return graphql("mutation($input: UpdateCheckInInput!) { updateCheckIn(input: $input) { checkIn { "
                + CHECK_IN_FIELDS + " } } }", Map.of("input", input), token(user));
    }

    GraphQlResponse delete(TestUser user, UUID checkInId) {
        return graphql("""
                mutation($input: DeleteCheckInInput!) { deleteCheckIn(input: $input) {
                  success user { id checkInsCount uniquePlacesCount } } }""",
                Map.of("input", Map.of("checkInId", checkInId.toString())), token(user));
    }

    GraphQlResponse checkIn(TestUser user, UUID id) {
        return graphql("query($id: ID!) { checkIn(id: $id) { " + CHECK_IN_FIELDS + " } }",
                Map.of("id", id.toString()), token(user));
    }

    GraphQlResponse userCheckIns(TestUser viewer, UUID userId, UUID placeId, Integer first, String after) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("userId", userId.toString());
        variables.put("placeId", placeId == null ? null : placeId.toString());
        variables.put("first", first);
        variables.put("after", after);
        return graphql("""
                query($userId: ID!, $placeId: ID, $first: Int, $after: String) {
                  userCheckIns(userId: $userId, placeId: $placeId, first: $first, after: $after) {
                    edges { cursor node { %s } } pageInfo { hasNextPage endCursor } } }""".formatted(CHECK_IN_FIELDS),
                variables, token(viewer));
    }

    GraphQlResponse placeCheckIns(TestUser viewer, UUID placeId, Integer first, String after) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("placeId", placeId.toString());
        variables.put("first", first);
        variables.put("after", after);
        return graphql("""
                query($placeId: ID!, $first: Int, $after: String) {
                  placeCheckIns(placeId: $placeId, first: $first, after: $after) {
                    edges { cursor node { %s } } pageInfo { hasNextPage endCursor } } }""".formatted(CHECK_IN_FIELDS),
                variables, token(viewer));
    }

    // ---- database views ---------------------------------------------------------------------------

    /** checkin_count, unique_place_count, city_count, country_count of the user. */
    Map<String, Object> stats(UUID userId) {
        return jdbc.queryForMap("""
                SELECT checkin_count, unique_place_count, city_count, country_count FROM user_stats WHERE user_id = ?""",
                userId);
    }

    int rows(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    int checkInRows(UUID userId) {
        return rows("SELECT count(*) FROM checkin WHERE user_id = ?", userId);
    }

    /** The recount that the counters must always equal. */
    void assertCountersMatchTheCheckIns(UUID userId) {
        int live = rows("SELECT count(*) FROM checkin WHERE user_id = ? AND deleted_at IS NULL", userId);
        int places = rows("SELECT count(DISTINCT place_id) FROM checkin WHERE user_id = ? AND deleted_at IS NULL", userId);
        int visitRows = rows("SELECT count(*) FROM user_place_visit WHERE user_id = ?", userId);
        int visitSum = rows("SELECT COALESCE(sum(visit_count), 0) FROM user_place_visit WHERE user_id = ?", userId);
        int cities = rows("""
                SELECT count(DISTINCT CASE WHEN p.country_code = 'TR' THEN p.province_code
                                           ELSE p.country_code || ':' || lower(btrim(p.admin_area)) END)
                FROM checkin c JOIN place p ON p.id = c.place_id
                WHERE c.user_id = ? AND c.deleted_at IS NULL
                  AND ((p.country_code = 'TR' AND p.province_code IS NOT NULL)
                       OR (p.country_code <> 'TR' AND p.admin_area IS NOT NULL))""", userId);
        int countries = rows("""
                SELECT count(DISTINCT p.country_code) FROM checkin c JOIN place p ON p.id = c.place_id
                WHERE c.user_id = ? AND c.deleted_at IS NULL""", userId);
        Map<String, Object> stats = stats(userId);
        assertThat(stats.get("checkin_count")).as("checkin_count").isEqualTo(live);
        assertThat(stats.get("unique_place_count")).as("unique_place_count").isEqualTo(places);
        assertThat(stats.get("city_count")).as("city_count").isEqualTo(cities);
        assertThat(stats.get("country_count")).as("country_count").isEqualTo(countries);
        assertThat(visitRows).as("visit rows").isEqualTo(places);
        assertThat(visitSum).as("visit counts").isEqualTo(live);
    }

    /**
     * The latitude at which a device due north of {@code lat} is as far from it as the radius allows: the greatest
     * position with a distance of at most {@code radiusMeters} (found by bisection on the production distance function).
     */
    static double latitudeAtRadius(double lat, double lng, int radiusMeters) {
        double low = 0;
        double high = 1;
        for (int i = 0; i < 200; i++) {
            double middle = (low + high) / 2;
            if (GeoDistance.meters(lat, lng, lat + middle, lng) <= radiusMeters) {
                low = middle;
            } else {
                high = middle;
            }
        }
        return lat + low;
    }
}
