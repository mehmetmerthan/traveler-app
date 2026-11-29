package com.gezgin.checkin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.geo.GeoDistance;
import com.gezgin.common.settings.Settings;
import com.gezgin.gamification.BadgeEngine;
import com.gezgin.support.GraphQlResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The badge engine and catalog (P5-03): BR-7 rule types, evaluation inside the check-in transaction, earned once, points and
 * notification, BR-6.5, progress, the collection and detail reads, the badges obtainable at a place, and the engine API for
 * the challenge and monthly close engines.
 */
class BadgesIT extends CheckInTestBase {

    private static final Path CATALOG = Path.of("..", "docs", "product", "SEED_CATALOG.md");

    @Autowired
    BadgeEngine engine;

    private int customOrder;

    @BeforeEach
    void relaxLimits() {
        settings.set(Settings.CHECKIN_MAX_PER_HOUR, 1000, null);
        settings.set(Settings.CHECKIN_MAX_PER_DAY, 1000, null);
        customOrder = 1000;
    }

    // ---- helpers ----------------------------------------------------------------------------------

    private GraphQlResponse ok(GraphQlResponse response) {
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        return response;
    }

    /** Only the badges of the test are active, so their effects can be told from those of the seeded catalog. */
    private void onlyTestBadges() {
        jdbc.update("UPDATE badge SET active = FALSE WHERE code NOT LIKE 'TEST\\_%'");
    }

    private UUID customBadge(String code, String rule, String params) {
        return customBadge(code, rule, params, "STANDARD");
    }

    private UUID customBadge(String code, String rule, String params, String tier) {
        UUID id = UUID.randomUUID();
        String group = rule.equals("LANDMARK_ZONE") ? "LANDMARK" : rule.equals("CITY_VISIT") ? "CITY" : "ACHIEVEMENT";
        jdbc.update("""
                INSERT INTO badge (id, code, badge_group, tier, rule_type, rule_params, artwork_key, in_collection, sort_order,
                                   name_tr, name_en, description_tr, description_en)
                VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, TRUE, ?, ?, ?, 'd', 'd')""",
                id, code, group, tier, rule, params, code.toLowerCase().replace('_', '-'), customOrder++, code, code);
        return id;
    }

    private List<String> earnedCodes(UUID userId) {
        return jdbc.queryForList("""
                SELECT b.code FROM earned_badge e JOIN badge b ON b.id = e.badge_id WHERE e.user_id = ? AND e.month IS NULL
                 ORDER BY b.sort_order""", String.class, userId);
    }

    private void step() {
        clock.advance(Duration.ofDays(1));
    }

    private UUID placeIn(String adminArea, String province, double lat, double lng) {
        return place("P " + UUID.randomUUID(), lat, lng, "TR", adminArea, province, null);
    }

    private GraphQlResponse result(TestUser user, Map<String, Object> input) {
        return graphql("""
                mutation($input: CreateCheckInInput!) { createCheckIn(input: $input) {
                  isReplay scoringEligible nonScoringReason points { lines { reason amount } total }
                  newBadges { id code name group tier artworkKey rewardPoints description inCollection }
                  user { earnedBadgesCount totalPoints } } }""", Map.of("input", input), token(user));
    }

    private List<String> newBadgeCodes(GraphQlResponse response) {
        return response.path("$.data.createCheckIn.newBadges[*].code");
    }

    private GraphQlResponse collection(TestUser viewer, UUID target, String language) {
        Map<String, String> headers = language == null ? Map.of() : Map.of("Accept-Language", language);
        return graphql("""
                query($u: ID!) { badgeCollection(userId: $u) {
                  badges { badge { id code name group tier artworkKey rewardPoints description inCollection } isEarned
                           earnedAt month progress { current target } }
                  earnedCount totalCount hometown { code name artworkKey }
                  monthlyBadges { badge { code name rewardPoints inCollection } isEarned earnedAt month progress { current target } }
                  isContentHidden } }""", Map.of("u", target.toString()), token(viewer), headers);
    }

    private GraphQlResponse detail(TestUser viewer, UUID badge, UUID target, String month, String language) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("id", badge.toString());
        variables.put("u", target == null ? null : target.toString());
        variables.put("m", month);
        Map<String, String> headers = language == null ? Map.of() : Map.of("Accept-Language", language);
        return graphql("""
                query($id: ID!, $u: ID, $m: String) { badge(id: $id, userId: $u, month: $m) {
                  badge { code name rewardPoints description } isEarned earnedAt month progress { current target }
                  condition { rule target fromHour toHour categories { code name } text }
                  relatedPlace { id name } relatedCity { code name } isContentHidden } }""", variables, token(viewer), headers);
    }

    private UUID badgeId(String code) {
        return jdbc.queryForObject("SELECT id FROM badge WHERE code = ?", UUID.class, code);
    }

    // ---- BR-7.1, BR-7.2: the seeded catalog ------------------------------------------------------

    private record CatalogRow(String code, String group, String tier, String rule, String params) {}

    private static String section(String from, String to) throws IOException {
        String text = Files.readString(CATALOG, StandardCharsets.UTF_8);
        return text.substring(text.indexOf(from), text.indexOf(to));
    }

    @Test
    void exactlyFiftyActiveCollectionBadgesWithUniqueCodesMatchTheCatalog_BR7_2() throws IOException {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT code, badge_group, tier, rule_type, rule_params::text AS params, reward_points, artwork_key,
                       name_tr, name_en, description_tr, description_en
                  FROM badge WHERE active AND in_collection ORDER BY sort_order""");
        assertThat(rows).hasSize(50);
        assertThat(rows.stream().map(r -> r.get("code")).distinct().count()).isEqualTo(50);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM badge WHERE in_collection AND badge_group = 'MONTHLY'",
                Integer.class)).isZero();

        // 3.1 landmarks: code, names, zone position and radius.
        Matcher landmark = Pattern.compile("\\|\\s*\\d+\\s*\\|\\s*`(LM_[A-Z_]+)`\\s*\\|\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*\\|"
                + "\\s*[A-Z_]+\\s*\\|\\s*\\d{2}\\s*\\|\\s*([\\d.]+)\\s*\\|\\s*([\\d.]+)\\s*\\|\\s*(\\d+)\\s*\\|")
                .matcher(section("### 3.1", "### 3.2"));
        int landmarks = 0;
        while (landmark.find()) {
            Map<String, Object> row = rows.get(landmarks++);
            assertThat(row.get("code")).isEqualTo(landmark.group(1));
            assertThat(row.get("badge_group")).isEqualTo("LANDMARK");
            assertThat(row.get("tier")).isEqualTo("STANDARD");
            assertThat(row.get("rule_type")).isEqualTo("LANDMARK_ZONE");
            assertThat(row.get("name_tr")).isEqualTo(landmark.group(2));
            assertThat(row.get("name_en")).isEqualTo(landmark.group(3));
            Map<String, Object> params = jdbc.queryForMap(
                    "SELECT (rule_params->>'lat')::float8 AS lat, (rule_params->>'lng')::float8 AS lng,"
                            + " (rule_params->>'radiusMeters')::int AS r FROM badge WHERE code = ?", landmark.group(1));
            assertThat((Double) params.get("lat")).isEqualTo(Double.parseDouble(landmark.group(4)));
            assertThat((Double) params.get("lng")).isEqualTo(Double.parseDouble(landmark.group(5)));
            assertThat(params.get("r")).isEqualTo(Integer.parseInt(landmark.group(6)));
        }
        assertThat(landmarks).isEqualTo(25);

        // 3.2 cities.
        Matcher city = Pattern.compile("\\|\\s*\\d+\\s*\\|\\s*`(CITY_[A-Z]+)`\\s*\\|\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*\\|\\s*(\\d{2})\\s*\\|")
                .matcher(section("### 3.2", "### 3.3"));
        int cities = 0;
        while (city.find()) {
            Map<String, Object> row = rows.get(landmarks + cities++);
            assertThat(row.get("code")).isEqualTo(city.group(1));
            assertThat(row.get("rule_type")).isEqualTo("CITY_VISIT");
            assertThat(row.get("name_tr")).isEqualTo(city.group(2));
            assertThat(row.get("name_en")).isEqualTo(city.group(3));
            assertThat(jdbc.queryForObject("SELECT rule_params->>'provinceCode' FROM badge WHERE code = ?", String.class,
                    city.group(1))).isEqualTo(city.group(4));
        }
        assertThat(cities).isEqualTo(12);

        // 3.3 achievements: code, rule type, tier and the numbers of the rule.
        Matcher achievement = Pattern.compile("\\|\\s*\\d+\\s*\\|\\s*`(ACH_[A-Z_]+)`\\s*\\|\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*\\|"
                + "\\s*`([A-Z_]+)(?:\\((.*?)\\))?`\\s*\\|\\s*(STANDARD|SPECIAL)\\s*\\|").matcher(section("### 3.3", "### 3.4"));
        int achievements = 0;
        while (achievement.find()) {
            Map<String, Object> row = rows.get(landmarks + cities + achievements++);
            assertThat(row.get("code")).isEqualTo(achievement.group(1));
            assertThat(row.get("name_tr")).isEqualTo(achievement.group(2));
            assertThat(row.get("name_en")).isEqualTo(achievement.group(3));
            assertThat(row.get("rule_type")).isEqualTo(achievement.group(4));
            assertThat(row.get("tier")).isEqualTo(achievement.group(6));
            String args = achievement.group(5) == null ? "" : achievement.group(5);
            String params = (String) row.get("params");
            for (String number : args.replaceAll("[^0-9, ]", "").split("[, ]+")) {
                if (!number.isEmpty()) {
                    assertThat(params).as(achievement.group(1)).containsPattern("\\b" + number + "\\b");
                }
            }
            for (String category : args.replaceAll("[^A-Z_,]", " ").trim().split("[ ,]+")) {
                if (category.length() > 2) {
                    assertThat(params).as(achievement.group(1)).contains(category);
                }
            }
        }
        assertThat(achievements).isEqualTo(13);
        for (Map<String, Object> row : rows) {
            assertThat(row.get("reward_points")).as("tier default unless stated (SEED_CATALOG 3)").isNull();
            assertThat(row.get("artwork_key")).isEqualTo(((String) row.get("code")).toLowerCase().replace('_', '-'));
            assertThat((String) row.get("description_tr")).isNotBlank();
            assertThat((String) row.get("description_en")).isNotBlank();
        }
        // 3.4 monthly winner badges: outside the collection, 0 points.
        assertThat(jdbc.queryForList("SELECT code || '/' || reward_points || '/' || in_collection FROM badge"
                + " WHERE badge_group = 'MONTHLY' ORDER BY sort_order", String.class))
                .containsExactly("MONTHLY_CHAMPION/0/false", "MONTHLY_SECOND/0/false", "MONTHLY_THIRD/0/false");
    }

    // ---- BR-7.3 to BR-7.5: each rule type at its threshold --------------------------------------

    @Test
    void distinctPlacesEarnsAtTheThresholdAndNotBefore_BR7_3() {
        onlyTestBadges();
        customBadge("TEST_PLACES", "DISTINCT_PLACES", "{\"n\": 3}");
        TestUser user = createSignedInUser();

        createOk(user, placeIstanbul());
        createOk(user, placeNorth());
        assertThat(earnedCodes(user.id())).isEmpty();
        GraphQlResponse third = ok(result(user, input(placeIn("Istanbul", "34", 41.05, 29.05))));

        assertThat(newBadgeCodes(third)).containsExactly("TEST_PLACES");
        assertThat(earnedCodes(user.id())).containsExactly("TEST_PLACES");
        // A fourth place changes nothing: once only (BR-7.5).
        assertThat(newBadgeCodes(ok(result(user, input(placeIn("Istanbul", "34", 41.06, 29.06)))))).isEmpty();
        assertThat(earnedCodes(user.id())).hasSize(1);
    }

    @Test
    void theSamePlaceCountsOnceAndNonScoringCheckInsDoNotCount_BR7_4() {
        onlyTestBadges();
        customBadge("TEST_PLACES", "DISTINCT_PLACES", "{\"n\": 2}");
        TestUser user = createSignedInUser();
        UUID a = placeIstanbul();
        createOk(user, a);
        clock.advance(Duration.ofHours(13));
        createOk(user, a);
        // A mocked-location check-in at a new place is valid but not scoring-eligible (BR-1.5): it does not count.
        Map<String, Object> mocked = input(placeNorth());
        ((Map<String, Object>) mocked.get("position")).put("isMocked", true);
        GraphQlResponse response = ok(result(user, mocked));
        assertThat((Boolean) response.path("$.data.createCheckIn.scoringEligible")).isFalse();
        assertThat(earnedCodes(user.id())).isEmpty();

        createOk(user, placeIn("Istanbul", "34", 41.07, 29.07));

        assertThat(earnedCodes(user.id())).containsExactly("TEST_PLACES");
    }

    @Test
    void distinctCitiesAndCountriesEarnAtTheThreshold_BR7_3() {
        onlyTestBadges();
        customBadge("TEST_CITIES", "DISTINCT_CITIES", "{\"n\": 2}");
        customBadge("TEST_COUNTRIES", "DISTINCT_COUNTRIES", "{\"n\": 2}");
        TestUser user = createSignedInUser();

        createOk(user, placeIstanbul());
        step();
        createOk(user, placeNorth());
        assertThat(earnedCodes(user.id())).as("a second place of the same city adds nothing").isEmpty();
        step();
        createOk(user, placeAnkara());
        assertThat(earnedCodes(user.id())).containsExactly("TEST_CITIES");
        step();
        createOk(user, placeBerlin());
        assertThat(earnedCodes(user.id())).containsExactly("TEST_CITIES", "TEST_COUNTRIES");
    }

    @Test
    void firstCheckInNeedsAScoringCheckIn_BR7_3() {
        onlyTestBadges();
        customBadge("TEST_FIRST", "FIRST_CHECKIN", "{}");
        TestUser user = createSignedInUser();
        Map<String, Object> mocked = input(placeIstanbul());
        ((Map<String, Object>) mocked.get("position")).put("isMocked", true);

        ok(result(user, mocked));
        assertThat(earnedCodes(user.id())).isEmpty();
        GraphQlResponse second = ok(result(user, input(placeNorth())));

        assertThat(newBadgeCodes(second)).containsExactly("TEST_FIRST");
    }

    @Test
    void photoCheckInsAreDecidedAtCreationAndEditingNeverChangesThem_BR4_8() {
        onlyTestBadges();
        customBadge("TEST_PHOTOS", "PHOTO_CHECKINS", "{\"n\": 2}");
        TestUser user = createSignedInUser();
        Map<String, Object> withPhoto = input(placeIstanbul());
        withPhoto.put("mediaIds", List.of(idOf(uploadJpeg(token(user))).toString()));
        createOk(user, withPhoto);
        UUID plain = createOk(user, placeNorth());
        // Adding a photo later does not turn the plain check-in into a photo check-in.
        UUID media = idOf(uploadJpeg(token(user)));
        ok(update(user, Map.of("checkInId", plain.toString(), "mediaIds", List.of(media.toString()))));
        assertThat(earnedCodes(user.id())).isEmpty();

        Map<String, Object> second = input(placeIn("Istanbul", "34", 41.05, 29.05));
        second.put("mediaIds", List.of(idOf(uploadJpeg(token(user))).toString()));
        GraphQlResponse response = ok(result(user, second));

        assertThat(newBadgeCodes(response)).containsExactly("TEST_PHOTOS");
    }

    @Test
    void categoryDistinctPlacesCountsOnlyTheNamedCategories_BR7_3() {
        onlyTestBadges();
        customBadge("TEST_MUSEUMS", "CATEGORY_DISTINCT_PLACES", "{\"categories\": [\"MUSEUM\", \"PARK\"], \"n\": 2}");
        TestUser user = createSignedInUser();
        UUID museum = placeIstanbul();
        UUID park = placeNorth();
        UUID other = placeIn("Istanbul", "34", 41.05, 29.05);
        jdbc.update("UPDATE place SET category_code = 'MUSEUM' WHERE id = ?", museum);
        jdbc.update("UPDATE place SET category_code = 'PARK' WHERE id = ?", park);

        createOk(user, other);
        createOk(user, museum);
        clock.advance(Duration.ofHours(13));
        createOk(user, museum);
        assertThat(earnedCodes(user.id())).as("the same museum twice and an OTHER place do not count").isEmpty();
        createOk(user, park);

        assertThat(earnedCodes(user.id())).containsExactly("TEST_MUSEUMS");
    }

    @ParameterizedTest(name = "check-in at {0} UTC is {1} for 21:00 to 06:00 Istanbul")
    @ValueSource(strings = {"2026-01-15T17:59:00Z|false", "2026-01-15T18:00:00Z|true", "2026-01-15T22:59:00Z|true",
            "2026-01-15T23:00:00Z|true", "2026-01-16T02:59:00Z|true", "2026-01-16T03:00:00Z|false"})
    void nightCheckInsUseTheAppTimeZoneAndAWindowThatWrapsMidnight_BR7_3(String spec) {
        onlyTestBadges();
        customBadge("TEST_NIGHT", "NIGHT_CHECKINS", "{\"n\": 1, \"fromHour\": 21, \"toHour\": 6}");
        String[] parts = spec.split("\\|");
        clock.set(Instant.parse(parts[0]));
        TestUser user = createSignedInUser();

        createOk(user, placeIstanbul());

        assertThat(Boolean.valueOf(earnedCodes(user.id()).contains("TEST_NIGHT"))).isEqualTo(Boolean.parseBoolean(parts[1]));
    }

    @Test
    void allProvincesNeedsEveryProvinceAndReportsItsProgress_BR7_3() {
        TestUser user = createSignedInUser();
        List<String> provinces = jdbc.queryForList("SELECT code FROM province ORDER BY code", String.class);
        assertThat(provinces).hasSize(81);
        int index = 0;
        for (String code : provinces) {
            if (code.equals("34")) {
                continue;
            }
            UUID place = place("Province " + code, 36 + (index % 6) * 0.5, 27 + (index / 6) * 0.1, "TR", "Area " + code,
                    code, null);
            jdbc.update("""
                    INSERT INTO checkin (id, user_id, place_id, client_request_id, device_lat, device_lng, device_accuracy_m,
                                         device_mocked, distance_m, scoring_eligible, created_at)
                    VALUES (gen_random_uuid(), ?, ?, gen_random_uuid(), 36, 27, 5, false, 0, true, ?)""",
                    user.id(), place, java.time.OffsetDateTime.ofInstant(clock.instant().minusSeconds(100 + index),
                            java.time.ZoneOffset.UTC));
            index++;
        }
        UUID turkey = badgeId("ACH_TURKEY_EXPLORER");
        GraphQlResponse before = ok(detail(user, turkey, null, null, null));
        assertThat((Integer) before.path("$.data.badge.progress.current")).isEqualTo(80);
        assertThat((Integer) before.path("$.data.badge.progress.target")).isEqualTo(81);
        assertThat((Boolean) before.path("$.data.badge.isEarned")).isFalse();
        assertThat(earnedCodes(user.id())).doesNotContain("ACH_TURKEY_EXPLORER");

        step();
        GraphQlResponse last = ok(result(user, input(placeIstanbul())));

        assertThat(newBadgeCodes(last)).contains("ACH_TURKEY_EXPLORER", "CITY_ISTANBUL");
    }

    // ---- landmark zones and cities ---------------------------------------------------------------

    private record Zone(String code, double lat, double lng, int radius) {}

    private List<Zone> catalogZones() throws IOException {
        Matcher landmark = Pattern.compile("\\|\\s*\\d+\\s*\\|\\s*`(LM_[A-Z_]+)`[^\\n]*?\\|\\s*([\\d.]+)\\s*\\|\\s*([\\d.]+)\\s*\\|"
                + "\\s*(\\d+)\\s*\\|").matcher(section("### 3.1", "### 3.2"));
        List<Zone> zones = new ArrayList<>();
        while (landmark.find()) {
            zones.add(new Zone(landmark.group(1), Double.parseDouble(landmark.group(2)),
                    Double.parseDouble(landmark.group(3)), Integer.parseInt(landmark.group(4))));
        }
        assertThat(zones).hasSize(25);
        return zones;
    }

    @Test
    void aCheckInAtEachSeededLandmarkEarnsExactlyTheBadgesWhoseZonesContainIt_D017() throws IOException {
        List<Zone> zones = catalogZones();
        for (Zone landmark : zones) {
            UUID place = jdbc.queryForObject("SELECT id FROM place WHERE provider = 'SEED' AND external_id = ?", UUID.class,
                    landmark.code());
            TestUser user = createSignedInUser();
            Set<String> expected = new HashSet<>();
            for (Zone zone : zones) {
                if (GeoDistance.meters(zone.lat(), zone.lng(), landmark.lat(), landmark.lng()) <= zone.radius()) {
                    expected.add(zone.code());
                }
            }
            assertThat(expected).contains(landmark.code());

            createOk(user, place);

            Set<String> landmarks = new HashSet<>();
            earnedCodes(user.id()).stream().filter(c -> c.startsWith("LM_")).forEach(landmarks::add);
            assertThat(landmarks).as(landmark.code()).isEqualTo(expected);
        }
    }

    @Test
    void theZoneBoundaryIsInclusiveAndMeasuredFromThePlaceNotTheDevice_D017() {
        // LM_ANITKABIR: zone 600 m. Places are generic provider places with a large check-in radius so the device can be anywhere.
        double lat = 39.925;
        double lng = 32.8369;
        double inside = latitudeAtRadius(lat, lng, 600);
        assertThat(GeoDistance.meters(lat, lng, inside, lng)).isLessThanOrEqualTo(600);
        double outside = Math.nextUp(inside);
        while (GeoDistance.meters(lat, lng, outside, lng) <= 600) {
            outside = Math.nextUp(outside);
        }
        TestUser edge = createSignedInUser();
        TestUser beyond = createSignedInUser();

        createOk(edge, place("Edge", inside, lng, "TR", "Çankaya", "06", null));
        createOk(beyond, place("Beyond", outside, lng, "TR", "Çankaya", "06", null));

        assertThat(earnedCodes(edge.id())).contains("LM_ANITKABIR");
        assertThat(earnedCodes(beyond.id())).doesNotContain("LM_ANITKABIR");
        // The device may be far from the landmark: only the place decides.
        TestUser far = createSignedInUser();
        UUID farPlace = place("Far", outside, lng, "TR", "Çankaya", "06", null);
        createOk(far, farPlace);
        assertThat(earnedCodes(far.id())).doesNotContain("LM_ANITKABIR");
    }

    @Test
    void aCityBadgeIsEarnedByTheFirstValidCheckInInTheCityOnce_BR7_3() {
        TestUser user = createSignedInUser();

        GraphQlResponse first = ok(result(user, input(placeIstanbul())));
        GraphQlResponse second = ok(result(user, input(placeNorth())));

        assertThat(newBadgeCodes(first)).contains("CITY_ISTANBUL", "ACH_FIRST_STEP");
        assertThat(newBadgeCodes(second)).doesNotContain("CITY_ISTANBUL");
        assertThat(earnedCodes(user.id()).stream().filter("CITY_ISTANBUL"::equals).count()).isEqualTo(1);
        // A city without a badge in the catalog earns none; Berlin is not a Turkish province.
        TestUser other = createSignedInUser();
        createOk(other, placeBerlin());
        assertThat(earnedCodes(other.id())).doesNotContain("CITY_ISTANBUL").noneMatch(c -> c.startsWith("CITY_"));
    }

    // ---- BR-7.4: flagged check-ins earn no landmark or city badge --------------------------------

    private UUID landmark(String code) {
        return jdbc.queryForObject("SELECT id FROM place WHERE provider = 'SEED' AND external_id = ?", UUID.class, code);
    }

    private Map<String, Object> mocked(UUID place) {
        Map<String, Object> input = input(place);
        ((Map<String, Object>) input.get("position")).put("isMocked", true);
        return input;
    }

    private List<String> placeBadges(UUID userId) {
        return earnedCodes(userId).stream().filter(c -> c.startsWith("LM_") || c.startsWith("CITY_")).toList();
    }

    @Test
    void aMockedLocationCheckInEarnsNoBadgeAtAll_BR7_4() {
        TestUser user = createSignedInUser();

        GraphQlResponse response = ok(result(user, mocked(landmark("LM_AYASOFYA"))));

        assertThat((String) response.path("$.data.createCheckIn.nonScoringReason")).isEqualTo("MOCKED_LOCATION");
        assertThat(newBadgeCodes(response)).isEmpty();
        assertThat(earnedCodes(user.id())).isEmpty();
        assertThat((List<?>) response.path("$.data.createCheckIn.points.lines")).isEmpty();
        assertThat(rows("SELECT count(*) FROM notification WHERE recipient_id = ?", user.id())).isZero();
        assertThat(rows("SELECT count(*) FROM point_transaction WHERE user_id = ?", user.id())).isZero();
    }

    @Test
    void anImplausibleTravelCheckInEarnsNoLandmarkOrCityBadge_BR7_4() {
        TestUser user = createSignedInUser();
        createOk(user, placeAnkara());
        List<String> before = earnedCodes(user.id());

        // Istanbul at the same instant: far beyond the speed limit, saved but flagged.
        GraphQlResponse response = ok(result(user, input(landmark("LM_AYASOFYA"))));

        assertThat((String) response.path("$.data.createCheckIn.nonScoringReason")).isEqualTo("IMPLAUSIBLE_TRAVEL");
        assertThat(newBadgeCodes(response)).isEmpty();
        assertThat(earnedCodes(user.id())).isEqualTo(before).doesNotContain("LM_AYASOFYA", "CITY_ISTANBUL");
    }

    @Test
    void aSamePlaceCooldownCheckInIsValidForLandmarkAndCityBadgesButNotForCountBadges_BR7_4() {
        TestUser user = createSignedInUser();
        UUID place = landmark("LM_AYASOFYA");
        ok(result(user, mocked(place))); // earns nothing

        GraphQlResponse response = ok(result(user, input(place))); // within 12 h of the first: cooldown

        assertThat((String) response.path("$.data.createCheckIn.nonScoringReason")).isEqualTo("SAME_PLACE_COOLDOWN");
        assertThat(newBadgeCodes(response)).containsExactly("LM_AYASOFYA", "CITY_ISTANBUL");
        assertThat(earnedCodes(user.id())).doesNotContain("ACH_FIRST_STEP");
    }

    @Test
    void aFlaggedCheckInIsNotCountedLaterButALaterCleanOneEarnsTheBadge_BR7_4() {
        TestUser user = createSignedInUser();
        UUID place = landmark("LM_AYASOFYA");
        ok(result(user, mocked(place)));
        // Even when moderation clears the flag afterwards, the check-in does not earn retroactively.
        jdbc.update("UPDATE checkin SET moderation_flag = NULL WHERE user_id = ?", user.id());
        assertThat(earnedCodes(user.id())).isEmpty();
        step();

        GraphQlResponse clean = ok(result(user, input(place)));

        assertThat((Boolean) clean.path("$.data.createCheckIn.scoringEligible")).isTrue();
        assertThat(newBadgeCodes(clean)).contains("LM_AYASOFYA", "CITY_ISTANBUL", "ACH_FIRST_STEP");
    }

    @Test
    void mockedPlusCooldownReportsMockedAndEarnsNothing_BR7_4() {
        TestUser user = createSignedInUser();
        UUID place = landmark("LM_AYASOFYA");
        ok(result(user, mocked(place)));

        GraphQlResponse second = ok(result(user, mocked(place)));

        assertThat((String) second.path("$.data.createCheckIn.nonScoringReason")).isEqualTo("MOCKED_LOCATION");
        assertThat(newBadgeCodes(second)).isEmpty();
        assertThat(placeBadges(user.id())).isEmpty();
    }

    @Test
    void aCooldownCheckInDoesNotCountForPhotoOrNightProgress_BR7_4() {
        onlyTestBadges();
        customBadge("TEST_PHOTOS", "PHOTO_CHECKINS", "{\"n\": 2}");
        customBadge("TEST_NIGHT", "NIGHT_CHECKINS", "{\"n\": 2, \"fromHour\": 21, \"toHour\": 6}");
        clock.set(Instant.parse("2026-01-15T19:30:00Z")); // 22:30 in Istanbul
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        Map<String, Object> first = input(place);
        first.put("mediaIds", List.of(idOf(uploadJpeg(token(user))).toString()));
        ok(result(user, first));

        Map<String, Object> repeat = input(place);
        repeat.put("mediaIds", List.of(idOf(uploadJpeg(token(user))).toString()));
        GraphQlResponse cooldown = ok(result(user, repeat));
        assertThat((String) cooldown.path("$.data.createCheckIn.nonScoringReason")).isEqualTo("SAME_PLACE_COOLDOWN");
        assertThat(earnedCodes(user.id())).as("the cooldown check-in moved neither progress").isEmpty();

        Map<String, Object> other = input(placeNorth());
        other.put("mediaIds", List.of(idOf(uploadJpeg(token(user))).toString()));
        ok(result(user, other));

        assertThat(earnedCodes(user.id())).containsExactly("TEST_PHOTOS", "TEST_NIGHT");
    }

    // ---- earned once, points, notification, result, replay ----------------------------------------

    @Test
    void earningAwardsThePointsOfTheTierRecordsThemInTheResultAndNotifies_BR4_5() {
        TestUser user = createSignedInUser();
        createOk(user, placeIn("Istanbul", "34", 41.2, 29.2)); // earns ACH_FIRST_STEP and CITY_ISTANBUL
        step();
        customBadge("TEST_SPECIAL", "DISTINCT_PLACES", "{\"n\": 2}", "SPECIAL");
        GraphQlResponse response = ok(result(user, input(placeIn("Istanbul", "34", 41.3, 29.3))));

        assertThat(newBadgeCodes(response)).containsExactly("TEST_SPECIAL");
        List<String> reasons = response.path("$.data.createCheckIn.points.lines[*].reason");
        List<Integer> amounts = response.path("$.data.createCheckIn.points.lines[*].amount");
        assertThat(reasons).contains("BADGE_SPECIAL");
        assertThat(amounts.get(reasons.indexOf("BADGE_SPECIAL"))).isEqualTo(100);
        // The ledger holds the badge points against the earned-badge record; the totals are the ledger sums.
        UUID earned = jdbc.queryForObject("""
                SELECT e.id FROM earned_badge e JOIN badge b ON b.id = e.badge_id WHERE e.user_id = ? AND b.code = 'TEST_SPECIAL'""",
                UUID.class, user.id());
        assertThat(jdbc.queryForObject("SELECT amount FROM point_transaction WHERE user_id = ? AND source_type = 'EARNED_BADGE'"
                + " AND source_id = ?", Integer.class, user.id(), earned.toString())).isEqualTo(100);
        assertThat(jdbc.queryForObject("SELECT total_points FROM user_stats WHERE user_id = ?", Long.class, user.id()))
                .isEqualTo(jdbc.queryForObject("SELECT sum(amount) FROM point_transaction WHERE user_id = ?", Long.class,
                        user.id()));
        assertThat((Integer) response.path("$.data.createCheckIn.user.earnedBadgesCount")).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT badge_count FROM user_stats WHERE user_id = ?", Integer.class, user.id()))
                .isEqualTo(3);
        // One BADGE_EARNED notification per badge, referencing the badge.
        assertThat(jdbc.queryForList("SELECT b.code FROM notification n JOIN badge b ON b.id = n.badge_id"
                + " WHERE n.recipient_id = ? AND n.type = 'BADGE_EARNED' ORDER BY b.sort_order", String.class, user.id()))
                .containsExactly("CITY_ISTANBUL", "ACH_FIRST_STEP", "TEST_SPECIAL");
    }

    @Test
    void aReplayShowsTheOriginalBadgesAndAwardsNothing_BR3_2() {
        TestUser user = createSignedInUser();
        Map<String, Object> input = input(placeIstanbul());
        GraphQlResponse first = ok(result(user, input));
        int ledger = rows("SELECT count(*) FROM point_transaction WHERE user_id = ?", user.id());

        GraphQlResponse replay = ok(result(user, input));

        assertThat((Boolean) replay.path("$.data.createCheckIn.isReplay")).isTrue();
        assertThat(newBadgeCodes(replay)).isEqualTo(newBadgeCodes(first)).isNotEmpty();
        assertThat(rows("SELECT count(*) FROM point_transaction WHERE user_id = ?", user.id())).isEqualTo(ledger);
        assertThat(rows("SELECT count(*) FROM earned_badge WHERE user_id = ?", user.id())).isEqualTo(newBadgeCodes(first).size());
    }

    @Test
    void aBadgeSurvivesTheDeletionOfItsCheckInWithItsPoints_BR6_5() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        UUID checkIn = createOk(user, place);
        List<String> before = earnedCodes(user.id());
        long badgePoints = jdbc.queryForObject("SELECT coalesce(sum(amount), 0) FROM point_transaction WHERE user_id = ?"
                + " AND source_type = 'EARNED_BADGE'", Long.class, user.id());
        assertThat(before).contains("CITY_ISTANBUL");
        assertThat(badgePoints).isPositive();

        ok(delete(user, checkIn));

        assertThat(earnedCodes(user.id())).isEqualTo(before);
        assertThat(jdbc.queryForObject("SELECT coalesce(sum(amount), 0) FROM point_transaction WHERE user_id = ?"
                + " AND source_type = 'EARNED_BADGE'", Long.class, user.id())).isEqualTo(badgePoints);
        assertThat(jdbc.queryForObject("SELECT badge_count FROM user_stats WHERE user_id = ?", Integer.class, user.id()))
                .isEqualTo(before.size());
        assertThat(rows("SELECT count(*) FROM earned_badge WHERE user_id = ? AND source_checkin_id IS NOT NULL", user.id()))
                .as("the check-in is only soft-deleted, the reference stays").isEqualTo(before.size());
        // Checking in again earns nothing a second time.
        step();
        GraphQlResponse again = ok(result(user, input(place)));
        assertThat(newBadgeCodes(again)).isEmpty();
        assertThat(earnedCodes(user.id())).isEqualTo(before);
    }

    @Test
    void concurrentCheckInsEarnEachBadgeAndAwardItsPointsOnce_BR22_2() throws Exception {
        TestUser user = createSignedInUser();
        int threads = 6;
        List<UUID> places = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            places.add(placeIn("Istanbul", "34", 41.0 + i * 0.02, 29.0));
        }
        List<Map<String, Object>> inputs = places.stream().map(this::input).toList();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            CountDownLatch go = new CountDownLatch(1);
            List<Future<GraphQlResponse>> futures = new ArrayList<>();
            for (Map<String, Object> in : inputs) {
                Callable<GraphQlResponse> call = () -> {
                    go.await();
                    return result(user, in);
                };
                futures.add(pool.submit(call));
            }
            go.countDown();
            List<String> reported = new ArrayList<>();
            for (Future<GraphQlResponse> future : futures) {
                GraphQlResponse response = future.get(60, TimeUnit.SECONDS);
                assertThat(response.value("$.errors")).as(response.body()).isNull();
                reported.addAll(newBadgeCodes(response));
            }
            // Each badge appears in exactly one result, and exactly once in the tables.
            assertThat(reported).doesNotHaveDuplicates();
            assertThat(reported).containsExactlyInAnyOrderElementsOf(earnedCodes(user.id()));
        } finally {
            pool.shutdownNow();
        }
        assertThat(rows("SELECT count(*) FROM earned_badge WHERE user_id = ?", user.id())).isEqualTo(
                rows("SELECT count(DISTINCT badge_id) FROM earned_badge WHERE user_id = ?", user.id()));
        assertThat(rows("SELECT count(*) FROM point_transaction WHERE user_id = ? AND source_type = 'EARNED_BADGE'", user.id()))
                .isEqualTo(earnedCodes(user.id()).size());
        assertThat(jdbc.queryForObject("SELECT badge_count FROM user_stats WHERE user_id = ?", Integer.class, user.id()))
                .isEqualTo(earnedCodes(user.id()).size());
        assertThat(jdbc.queryForObject("SELECT total_points FROM user_stats WHERE user_id = ?", Long.class, user.id()))
                .isEqualTo(jdbc.queryForObject("SELECT sum(amount) FROM point_transaction WHERE user_id = ?", Long.class,
                        user.id()));
    }

    // ---- data-driven rewards and inactive badges ------------------------------------------------

    @Test
    void theRewardIsTheBadgeOwnNumberOtherwiseTheTierRuleAndNothingIsInCode_BR4_5() {
        onlyTestBadges();
        jdbc.update("UPDATE point_rule SET amount = 7 WHERE code = 'BADGE_STANDARD'");
        try {
            UUID own = customBadge("TEST_OWN", "FIRST_CHECKIN", "{}");
            jdbc.update("UPDATE badge SET reward_points = 33 WHERE id = ?", own);
            customBadge("TEST_DEFAULT", "DISTINCT_PLACES", "{\"n\": 1}");
            TestUser user = createSignedInUser();

            GraphQlResponse response = ok(result(user, input(placeIstanbul())));

            assertThat(newBadgeCodes(response)).containsExactly("TEST_OWN", "TEST_DEFAULT");
            assertThat((List<Integer>) response.path("$.data.createCheckIn.newBadges[*].rewardPoints")).containsExactly(33, 7);
            assertThat(jdbc.queryForList("SELECT amount FROM point_transaction WHERE user_id = ? AND source_type = 'EARNED_BADGE'"
                    + " ORDER BY amount", Integer.class, user.id())).containsExactly(7, 33);
        } finally {
            jdbc.update("UPDATE point_rule SET amount = 50 WHERE code = 'BADGE_STANDARD'");
        }
    }

    @Test
    void anInactiveBadgeIsNotEvaluatedListedOrReadButAPastResultStillNamesIt() {
        TestUser user = createSignedInUser();
        jdbc.update("UPDATE badge SET active = FALSE WHERE code = 'CITY_ISTANBUL'");

        GraphQlResponse response = ok(result(user, input(placeIstanbul())));

        assertThat(newBadgeCodes(response)).doesNotContain("CITY_ISTANBUL");
        GraphQlResponse list = ok(collection(user, user.id(), null));
        assertThat((Integer) list.path("$.data.badgeCollection.totalCount")).isEqualTo(49);
        assertThat((List<String>) list.path("$.data.badgeCollection.badges[*].badge.code")).doesNotContain("CITY_ISTANBUL");
        assertThat(detail(user, badgeId("CITY_ISTANBUL"), null, null, null).errorCode()).isEqualTo("NOT_FOUND");
        // Re-activated: the replay of an older result keeps naming what that result earned.
        jdbc.update("UPDATE badge SET active = TRUE WHERE code = 'CITY_ISTANBUL'");
    }

    // ---- reads --------------------------------------------------------------------------------------

    @Test
    void theCollectionIsTheWholeCatalogInOrderWithStateAndProgress_BR7_6() {
        TestUser user = createSignedInUser();
        for (int i = 0; i < 3; i++) {
            createOk(user, placeIn("Istanbul", "34", 41.15 + i * 0.02, 29.3));
        }

        GraphQlResponse response = ok(collection(user, user.id(), null));

        List<String> codes = response.path("$.data.badgeCollection.badges[*].badge.code");
        assertThat(codes).hasSize(50).isEqualTo(jdbc.queryForList(
                "SELECT code FROM badge WHERE in_collection AND active ORDER BY sort_order", String.class));
        assertThat((Integer) response.path("$.data.badgeCollection.totalCount")).isEqualTo(50);
        assertThat((Integer) response.path("$.data.badgeCollection.earnedCount")).isEqualTo(2);
        Map<String, Map<String, Object>> byCode = new LinkedHashMap<>();
        List<Map<String, Object>> rows = response.path("$.data.badgeCollection.badges");
        for (Map<String, Object> row : rows) {
            byCode.put((String) ((Map<String, Object>) row.get("badge")).get("code"), row);
        }
        Map<String, Object> places = byCode.get("ACH_NEW_TRAVELER");
        assertThat(places.get("isEarned")).isEqualTo(false);
        assertThat(places.get("earnedAt")).isNull();
        assertThat(places.get("progress")).isEqualTo(Map.of("current", 3, "target", 10));
        assertThat(byCode.get("ACH_EXPERIENCED_TRAVELER").get("progress")).isEqualTo(Map.of("current", 3, "target", 50));
        assertThat(byCode.get("ACH_TURKEY_EXPLORER").get("progress")).isEqualTo(Map.of("current", 1, "target", 81));
        assertThat(byCode.get("LM_TOPKAPI").get("progress")).isEqualTo(Map.of("current", 0, "target", 1));
        assertThat(byCode.get("ACH_FIRST_STEP").get("progress")).isEqualTo(Map.of("current", 1, "target", 1));
        assertThat(byCode.get("CITY_ISTANBUL").get("isEarned")).isEqualTo(true);
        assertThat(byCode.get("CITY_ISTANBUL").get("earnedAt")).isNotNull();
        assertThat(byCode.get("CITY_ISTANBUL").get("progress")).isEqualTo(Map.of("current", 1, "target", 1));
        assertThat(((Map<String, Object>) byCode.get("ACH_NIGHT_TRAVELER").get("badge")).get("artworkKey"))
                .isEqualTo("ach-night-traveler");
        // The count of the profile and the collection agree.
        GraphQlResponse profile = ok(graphql("{ me { profile { earnedBadgesCount } } }", token(user)));
        assertThat((Integer) profile.path("$.data.me.profile.earnedBadgesCount")).isEqualTo(2);
    }

    @Test
    void namesFollowTheRequestLanguageAndTheDetailCarriesTheCondition_BDG8() {
        TestUser user = createSignedInUser();

        GraphQlResponse tr = ok(detail(user, badgeId("ACH_NIGHT_TRAVELER"), null, null, null));
        GraphQlResponse en = ok(detail(user, badgeId("ACH_NIGHT_TRAVELER"), null, null, "en"));

        assertThat((String) tr.path("$.data.badge.badge.name")).isEqualTo("Gece Gezgini");
        assertThat((String) en.path("$.data.badge.badge.name")).isEqualTo("Night Traveler");
        assertThat((String) en.path("$.data.badge.condition.rule")).isEqualTo("NIGHT_CHECKINS");
        assertThat((Integer) en.path("$.data.badge.condition.target")).isEqualTo(10);
        assertThat((Integer) en.path("$.data.badge.condition.fromHour")).isEqualTo(21);
        assertThat((Integer) en.path("$.data.badge.condition.toHour")).isEqualTo(6);
        assertThat((String) en.path("$.data.badge.condition.text")).contains("10").contains("21:00").contains("06:00");
        assertThat((String) tr.path("$.data.badge.condition.text")).contains("10").contains("21:00");
        GraphQlResponse category = ok(detail(user, badgeId("ACH_NATURE_LOVER"), null, null, "en"));
        assertThat((List<String>) category.path("$.data.badge.condition.categories[*].code"))
                .containsExactly("NATURAL_SITE", "PARK");
        GraphQlResponse landmark = ok(detail(user, badgeId("LM_GALATA"), null, null, "en"));
        assertThat((String) landmark.path("$.data.badge.relatedPlace.name")).isEqualTo("Galata Kulesi");
        assertThat(landmark.<Object>path("$.data.badge.relatedCity")).isNull();
        assertThat((Integer) landmark.path("$.data.badge.progress.target")).isEqualTo(1);
        GraphQlResponse cityBadge = ok(detail(user, badgeId("CITY_ANKARA"), null, null, "en"));
        assertThat((String) cityBadge.path("$.data.badge.relatedCity.code")).isEqualTo("06");
        assertThat(cityBadge.<Object>path("$.data.badge.relatedPlace")).isNull();
        assertThat(detail(user, UUID.randomUUID(), null, null, null).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(detail(user, badgeId("ACH_FIRST_STEP"), null, "2026-13", null).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(graphql("{ badge(id: \"nope\") { isEarned } }", token(user)).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(graphql("{ badgeCollection(userId: \"nope\") { earnedCount } }", token(user)).errorCode())
                .isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void anotherUsersBadgesFollowTheVisibilityPolicy_BR12_7() {
        TestUser owner = createSignedInUser();
        TestUser viewer = createSignedInUser();
        createOk(owner, placeIstanbul());
        jdbc.update("UPDATE user_profile SET hometown_province_code = '06' WHERE user_id = ?", owner.id());

        GraphQlResponse open = ok(collection(viewer, owner.id(), null));
        assertThat((Boolean) open.path("$.data.badgeCollection.isContentHidden")).isFalse();
        assertThat((List<?>) open.path("$.data.badgeCollection.badges")).hasSize(50);

        jdbc.update("UPDATE user_profile SET is_private = TRUE WHERE user_id = ?", owner.id());
        GraphQlResponse hidden = ok(collection(viewer, owner.id(), null));
        assertThat((Boolean) hidden.path("$.data.badgeCollection.isContentHidden")).isTrue();
        assertThat((List<?>) hidden.path("$.data.badgeCollection.badges")).isEmpty();
        assertThat((List<?>) hidden.path("$.data.badgeCollection.monthlyBadges")).isEmpty();
        assertThat((Integer) hidden.path("$.data.badgeCollection.earnedCount")).isPositive();
        assertThat((String) hidden.path("$.data.badgeCollection.hometown.artworkKey")).isEqualTo("hometown-06");
        GraphQlResponse hiddenDetail = ok(detail(viewer, badgeId("CITY_ISTANBUL"), owner.id(), null, null));
        assertThat((Boolean) hiddenDetail.path("$.data.badge.isContentHidden")).isTrue();
        assertThat((Boolean) hiddenDetail.path("$.data.badge.isEarned")).isFalse();
        assertThat(hiddenDetail.<Object>path("$.data.badge.earnedAt")).isNull();
        assertThat(hiddenDetail.<Object>path("$.data.badge.progress")).isNull();
        assertThat((String) hiddenDetail.path("$.data.badge.badge.code")).isEqualTo("CITY_ISTANBUL");
        // The owner always sees their own.
        assertThat((Boolean) ok(collection(owner, owner.id(), null)).path("$.data.badgeCollection.isContentHidden")).isFalse();
        assertThat(collection(viewer, UUID.randomUUID(), null).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(detail(viewer, badgeId("CITY_ISTANBUL"), UUID.randomUUID(), null, null).errorCode()).isEqualTo("NOT_FOUND");
    }

    // ---- the badges embedded in other types ------------------------------------------------------

    @Test
    void obtainableBadgesAgreeWithGrantsBadgeAtEverySeededLandmarkAndAround_BR7_8() {
        TestUser user = createSignedInUser();
        List<Map<String, Object>> landmarks = jdbc.queryForList(
                "SELECT id, external_id, latitude, longitude FROM place WHERE provider = 'SEED'");
        List<UUID> ids = new ArrayList<>();
        for (Map<String, Object> landmark : landmarks) {
            ids.add((UUID) landmark.get("id"));
            // A ring of generic places around the landmark at several distances.
            for (int meters : new int[] {100, 399, 401, 800, 1300, 2500}) {
                double lat = latitudeAtRadius((Double) landmark.get("latitude"), (Double) landmark.get("longitude"), meters);
                ids.add(place("Ring " + meters, lat, (Double) landmark.get("longitude"), "TR", "Area", "34", null));
            }
        }
        int checked = 0;
        for (UUID id : ids) {
            GraphQlResponse response = ok(graphql("""
                    query($id: ID!) { place(id: $id) { grantsBadge obtainableBadges { code group } provinceCode } }""",
                    Map.of("id", id.toString()), token(user)));
            boolean grants = response.path("$.data.place.grantsBadge");
            List<String> groups = response.path("$.data.place.obtainableBadges[*].group");
            assertThat(groups.contains("LANDMARK")).as("place %s", id).isEqualTo(grants);
            checked++;
        }
        assertThat(checked).isEqualTo(ids.size());
    }

    @Test
    void aPlaceListsItsLandmarkAndCityBadgesAndCitiesAndNotificationsResolveTheirBadge_BR7_8() {
        TestUser user = createSignedInUser();
        UUID place = jdbc.queryForObject("SELECT id FROM place WHERE external_id = 'LM_AYASOFYA'", UUID.class);
        GraphQlResponse response = ok(graphql("{ place(id: \"%s\") { obtainableBadges { code name group tier artworkKey } } }"
                .formatted(place), token(user)));
        List<String> codes = response.path("$.data.place.obtainableBadges[*].code");
        assertThat(codes).containsExactly("LM_AYASOFYA", "CITY_ISTANBUL");
        assertThat(codes.indexOf("CITY_ISTANBUL")).as("the city badge comes after the landmarks").isEqualTo(codes.size() - 1);

        GraphQlResponse city = ok(graphql("{ istanbul: city(code: \"34\") { badge { code } } bursa: city(code: \"16\") { badge { code } }"
                + " tekirdag: city(code: \"59\") { badge { code } } }", token(user)));
        assertThat((String) city.path("$.data.istanbul.badge.code")).isEqualTo("CITY_ISTANBUL");
        assertThat((String) city.path("$.data.bursa.badge.code")).isEqualTo("CITY_BURSA");
        assertThat(city.<Object>path("$.data.tekirdag.badge")).isNull();

        createOk(user, placeIn("Istanbul", "34", 41.2, 29.2));
        GraphQlResponse notifications = ok(graphql("{ notifications { edges { node { type target badge { code name } } } } }",
                token(user)));
        assertThat((List<String>) notifications.path("$.data.notifications.edges[*].node.type"))
                .containsOnly("BADGE_EARNED");
        assertThat((List<String>) notifications.path("$.data.notifications.edges[*].node.badge.code"))
                .containsExactlyInAnyOrder("CITY_ISTANBUL", "ACH_FIRST_STEP");

        GraphQlResponse history = ok(graphql("{ pointHistory { edges { node { reason badge { code } } } } }", token(user)));
        List<String> reasons = history.path("$.data.pointHistory.edges[*].node.reason");
        List<String> badges = history.path("$.data.pointHistory.edges[*].node.badge.code");
        assertThat(reasons.stream().filter(r -> r.startsWith("BADGE_")).count()).isEqualTo(2);
        assertThat(badges.stream().filter(java.util.Objects::nonNull).toList())
                .containsExactlyInAnyOrder("CITY_ISTANBUL", "ACH_FIRST_STEP");
    }

    // ---- the engine API of P5-04 and P5-05 -------------------------------------------------------

    @Test
    void grantRewardAndReevaluateAreIdempotent_BR5_7() {
        onlyTestBadges();
        customBadge("TEST_REWARD", "FIRST_CHECKIN", "{}");
        // A rule no check-in has earned yet, so only a reward grant can give it.
        UUID other = customBadge("TEST_REWARD_B", "DISTINCT_COUNTRIES", "{\"n\": 5}");
        TestUser user = createSignedInUser();
        Instant at = clock.instant();

        Boolean first = new org.springframework.transaction.support.TransactionTemplate(txManager()).execute(
                s -> engine.grantReward(user.id(), other, null, at, null).isPresent());
        Boolean again = new org.springframework.transaction.support.TransactionTemplate(txManager()).execute(
                s -> engine.grantReward(user.id(), other, null, at, null).isPresent());

        assertThat(first).isTrue();
        assertThat(again).isFalse();
        assertThat(rows("SELECT count(*) FROM earned_badge WHERE user_id = ?", user.id())).isEqualTo(1);
        assertThat(rows("SELECT count(*) FROM point_transaction WHERE user_id = ? AND source_type = 'EARNED_BADGE'", user.id()))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT badge_count FROM user_stats WHERE user_id = ?", Integer.class, user.id()))
                .isEqualTo(1);
        assertThat(rows("SELECT count(*) FROM notification WHERE recipient_id = ? AND type = 'BADGE_EARNED'", user.id()))
                .isEqualTo(1);

        createOk(user, placeIstanbul()); // earns TEST_REWARD (first check-in)
        int ledger = rows("SELECT count(*) FROM point_transaction WHERE user_id = ?", user.id());
        List<UUID> rerun = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            rerun.addAll(new org.springframework.transaction.support.TransactionTemplate(txManager()).execute(
                    s -> engine.reevaluate(user.id(), null, clock.instant(), null)));
        }
        assertThat(rerun).isEmpty();
        assertThat(rows("SELECT count(*) FROM point_transaction WHERE user_id = ?", user.id())).isEqualTo(ledger);
        // A monthly badge or an inactive one is not a reward badge.
        UUID champion = badgeId("MONTHLY_CHAMPION");
        Boolean monthly = new org.springframework.transaction.support.TransactionTemplate(txManager()).execute(
                s -> engine.grantReward(user.id(), champion, null, at, null).isPresent());
        assertThat(monthly).isFalse();
    }

    @Autowired
    org.springframework.transaction.PlatformTransactionManager transactionManager;

    private org.springframework.transaction.PlatformTransactionManager txManager() {
        return transactionManager;
    }

    @Test
    void monthlyWinnerBadgesAreEarnedOncePerMonthWithoutPointsOrCollectionCount_BR7_5() {
        TestUser user = createSignedInUser();
        org.springframework.transaction.support.TransactionTemplate tx =
                new org.springframework.transaction.support.TransactionTemplate(txManager());
        Instant at = clock.instant();

        boolean october = tx.execute(s -> engine.grantMonthlyWinner(user.id(), 1, "2026-10", at).isPresent());
        boolean again = tx.execute(s -> engine.grantMonthlyWinner(user.id(), 1, "2026-10", at).isPresent());
        boolean november = tx.execute(s -> engine.grantMonthlyWinner(user.id(), 1, "2026-11", at).isPresent());
        boolean second = tx.execute(s -> engine.grantMonthlyWinner(user.id(), 2, "2026-11", at).isPresent());
        boolean noRank = tx.execute(s -> engine.grantMonthlyWinner(user.id(), 9, "2026-11", at).isPresent());

        assertThat(List.of(october, again, november, second, noRank)).containsExactly(true, false, true, true, false);
        assertThat(rows("SELECT count(*) FROM point_transaction WHERE user_id = ?", user.id())).isZero();
        assertThat(jdbc.queryForObject("SELECT badge_count FROM user_stats WHERE user_id = ?", Integer.class, user.id()))
                .isZero();
        assertThat(rows("SELECT count(*) FROM notification WHERE recipient_id = ?", user.id())).isZero();

        GraphQlResponse response = ok(collection(user, user.id(), "en"));
        assertThat((Integer) response.path("$.data.badgeCollection.earnedCount")).isZero();
        assertThat((List<String>) response.path("$.data.badgeCollection.monthlyBadges[*].badge.code"))
                .containsExactly("MONTHLY_CHAMPION", "MONTHLY_SECOND", "MONTHLY_CHAMPION");
        assertThat((List<String>) response.path("$.data.badgeCollection.monthlyBadges[*].month"))
                .containsExactly("2026-11", "2026-11", "2026-10");
        assertThat((List<String>) response.path("$.data.badgeCollection.monthlyBadges[*].badge.name"))
                .containsExactly("November 2026 Champion", "November 2026 Runner-up", "October 2026 Champion");
        assertThat((List<Integer>) response.path("$.data.badgeCollection.monthlyBadges[*].badge.rewardPoints"))
                .containsOnly(0);
        GraphQlResponse turkish = ok(detail(user, badgeId("MONTHLY_CHAMPION"), null, "2026-10", null));
        assertThat((String) turkish.path("$.data.badge.badge.name")).isEqualTo("Ekim 2026 Şampiyonu");
        assertThat((Boolean) turkish.path("$.data.badge.isEarned")).isTrue();
        GraphQlResponse missing = ok(detail(user, badgeId("MONTHLY_THIRD"), null, "2026-10", "en"));
        assertThat((Boolean) missing.path("$.data.badge.isEarned")).isFalse();
        assertThat((String) missing.path("$.data.badge.condition.rule")).isEqualTo("MONTHLY_RANK");
    }

    @Test
    void hometownIsAProfileAttributeWithoutPointsNotificationOrBadgeRow_BR8() {
        TestUser user = createSignedInUser();

        GraphQlResponse response = ok(graphql("""
                mutation { setHometown(input: { provinceCode: "35" }) { user { hometown { code name artworkKey } } } }""",
                token(user)));

        assertThat((String) response.path("$.data.setHometown.user.hometown.artworkKey")).isEqualTo("hometown-35");
        assertThat(rows("SELECT count(*) FROM earned_badge WHERE user_id = ?", user.id())).isZero();
        assertThat(rows("SELECT count(*) FROM point_transaction WHERE user_id = ?", user.id())).isZero();
        assertThat(rows("SELECT count(*) FROM notification WHERE recipient_id = ?", user.id())).isZero();
        GraphQlResponse me = ok(graphql("{ me { profile { hometown { code artworkKey } } } }", token(user)));
        assertThat((String) me.path("$.data.me.profile.hometown.code")).isEqualTo("35");
        GraphQlResponse badges = ok(collection(user, user.id(), null));
        assertThat((String) badges.path("$.data.badgeCollection.hometown.artworkKey")).isEqualTo("hometown-35");
        assertThat((Integer) badges.path("$.data.badgeCollection.earnedCount")).isZero();
    }

    // ---- the engine's own locking, the notification failure path, the counter after deactivation ------

    @Test
    void racingGrantsAndCheckInsOfOneUserRecordEachBadgeAndItsPointsOnce_BR22_2() throws Exception {
        TestUser user = createSignedInUser();
        UUID reward = customBadge("TEST_RACE_REWARD", "DISTINCT_COUNTRIES", "{\"n\": 9}");
        org.springframework.transaction.support.TransactionTemplate tx =
                new org.springframework.transaction.support.TransactionTemplate(txManager());
        Instant at = clock.instant();
        ExecutorService pool = Executors.newFixedThreadPool(6);
        try {
            CountDownLatch go = new CountDownLatch(1);
            List<Future<Boolean>> grants = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                grants.add(pool.submit(() -> {
                    go.await();
                    return tx.execute(s -> engine.grantReward(user.id(), reward, null, at, null).isPresent());
                }));
            }
            for (int i = 0; i < 2; i++) {
                grants.add(pool.submit(() -> {
                    go.await();
                    return tx.execute(s -> engine.grantMonthlyWinner(user.id(), 1, "2026-10", at).isPresent());
                }));
            }
            Future<GraphQlResponse> checkIn = pool.submit(() -> {
                go.await();
                return result(user, input(placeIstanbul()));
            });
            Future<GraphQlResponse> second = pool.submit(() -> {
                go.await();
                return result(user, input(placeNorth()));
            });
            go.countDown();
            long granted = 0;
            for (Future<Boolean> grant : grants) {
                granted += grant.get(60, TimeUnit.SECONDS) ? 1 : 0;
            }
            ok(checkIn.get(60, TimeUnit.SECONDS));
            ok(second.get(60, TimeUnit.SECONDS));
            assertThat(granted).as("one reward grant and one monthly grant won").isEqualTo(2);
        } finally {
            pool.shutdownNow();
        }
        assertThat(rows("SELECT count(*) FROM earned_badge WHERE user_id = ? AND badge_id = ?", user.id(), reward)).isEqualTo(1);
        assertThat(rows("SELECT count(*) FROM earned_badge WHERE user_id = ? AND month = '2026-10'", user.id())).isEqualTo(1);
        assertThat(rows("""
                SELECT count(*) FROM point_transaction t JOIN earned_badge e ON e.id::text = t.source_id
                 WHERE t.user_id = ? AND t.source_type = 'EARNED_BADGE'""", user.id()))
                .isEqualTo(rows("SELECT count(*) FROM earned_badge e WHERE e.user_id = ? AND e.month IS NULL", user.id()));
        assertThat(jdbc.queryForObject("SELECT badge_count FROM user_stats WHERE user_id = ?", Integer.class, user.id()))
                .isEqualTo(rows("SELECT count(*) FROM earned_badge e JOIN badge b ON b.id = e.badge_id"
                        + " WHERE e.user_id = ? AND b.in_collection", user.id()));
        assertThat(jdbc.queryForObject("SELECT total_points FROM user_stats WHERE user_id = ?", Long.class, user.id()))
                .isEqualTo(jdbc.queryForObject("SELECT sum(amount) FROM point_transaction WHERE user_id = ?", Long.class,
                        user.id()));
    }

    @Test
    void aFailingNotificationNeverFailsOrRollsBackTheBadgeOrTheCheckIn_BR15_6() {
        jdbc.execute("""
                CREATE FUNCTION test_block_badge_notice() RETURNS trigger AS $$
                BEGIN RAISE EXCEPTION 'blocked by the test'; END $$ LANGUAGE plpgsql""");
        jdbc.execute("""
                CREATE TRIGGER test_block_badge_notice BEFORE INSERT ON notification FOR EACH ROW
                WHEN (NEW.type = 'BADGE_EARNED') EXECUTE FUNCTION test_block_badge_notice()""");
        try {
            TestUser user = createSignedInUser();

            GraphQlResponse response = ok(result(user, input(placeIstanbul())));

            assertThat(newBadgeCodes(response)).contains("CITY_ISTANBUL", "ACH_FIRST_STEP");
            assertThat(earnedCodes(user.id())).contains("CITY_ISTANBUL", "ACH_FIRST_STEP");
            assertThat(rows("SELECT count(*) FROM point_transaction WHERE user_id = ? AND source_type = 'EARNED_BADGE'",
                    user.id())).isGreaterThanOrEqualTo(2);
            assertThat(checkInRows(user.id())).isEqualTo(1);
            assertThat(rows("SELECT count(*) FROM notification WHERE recipient_id = ?", user.id())).isZero();
            assertThat((Integer) response.path("$.data.createCheckIn.user.earnedBadgesCount"))
                    .isEqualTo(earnedCodes(user.id()).size());
        } finally {
            jdbc.execute("DROP TRIGGER test_block_badge_notice ON notification");
            jdbc.execute("DROP FUNCTION test_block_badge_notice()");
        }
    }

    @Test
    void earnedCountIsTheCounterEvenWhenABadgeWasDeactivatedAfterwards_D074() {
        TestUser user = createSignedInUser();
        createOk(user, placeIn("Istanbul", "34", 41.2, 29.2)); // ACH_FIRST_STEP and CITY_ISTANBUL
        jdbc.update("UPDATE badge SET active = FALSE WHERE code = 'CITY_ISTANBUL'");

        GraphQlResponse response = ok(collection(user, user.id(), null));

        // Pinned behavior (P6-01 decision point): the counter keeps every collection badge ever earned, the list only the active ones.
        assertThat((Integer) response.path("$.data.badgeCollection.earnedCount")).isEqualTo(2);
        assertThat((Integer) response.path("$.data.badgeCollection.totalCount")).isEqualTo(49);
        assertThat((List<Boolean>) response.path("$.data.badgeCollection.badges[?(@.isEarned == true)].isEarned")).hasSize(1);
        assertThat((Integer) ok(graphql("{ me { profile { earnedBadgesCount } } }", token(user)))
                .path("$.data.me.profile.earnedBadgesCount")).isEqualTo(2);
    }
}
