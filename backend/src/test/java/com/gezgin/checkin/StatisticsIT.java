package com.gezgin.checkin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.settings.Settings;
import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * PRD section 24 (STA-1 to STA-3), BR-21, BR-1.3, BR-1.6, BR-6, BR-12.7 (P5-06): every figure of {@code userStatistics}, the streak in the
 * app time zone, the 81-province progress, deletion effects and privacy gating. The clock is the controlled test clock (BR-1.8).
 */
class StatisticsIT extends CheckInTestBase {

    private static final String STATISTICS = """
            query($u: ID!) { userStatistics(userId: $u) {
              totalCheckIns uniquePlaces citiesVisited countriesVisited totalPoints monthlyPoints month badgesEarned
              challengesCompleted mostVisitedPlace { place { id name } visitCount }
              mostVisitedCity { key name provinceCode countryCode visitCount } longestStreakDays
              categoryDistribution { category { code name iconKey } placesCount }
              provinces { visited total visitedCodes } } }""";

    @BeforeEach
    void relaxLimits() {
        settings.set(Settings.CHECKIN_MAX_PER_HOUR, 1000, null);
        settings.set(Settings.CHECKIN_MAX_PER_DAY, 1000, null);
    }

    // ---- helpers ----------------------------------------------------------------------------------

    private GraphQlResponse stats(TestUser viewer, Object userId) {
        return graphql(STATISTICS, Map.of("u", userId.toString()), token(viewer));
    }

    /** The statistics of a user as that user, which must succeed. */
    private GraphQlResponse own(TestUser user) {
        GraphQlResponse response = stats(user, user.id());
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        return response;
    }

    private void at(String instant) {
        clock.set(Instant.parse(instant));
    }

    /** A check-in of the user at the place at the given instant. */
    private UUID checkInAt(TestUser user, UUID place, String instant) {
        at(instant);
        return createOk(user, place);
    }

    private int streak(TestUser user) {
        return own(user).path("$.data.userStatistics.longestStreakDays");
    }

    /** A place with a chosen id and category (the id is only changed before anything refers to the place). */
    private UUID placeWith(UUID id, double lat, double lng) {
        UUID created = place("P " + id, lat, lng, "TR", "Istanbul", "34", null);
        jdbc.update("UPDATE place SET id = ? WHERE id = ?", id, created);
        return id;
    }

    private UUID categorized(String category, double lat, double lng) {
        UUID id = place("C " + UUID.randomUUID(), lat, lng);
        jdbc.update("UPDATE place SET category_code = ? WHERE id = ?", category, id);
        return id;
    }

    /** A visit arranged directly: the check-in row and the visit row, as the pipeline writes them (no counters, no awards). */
    private void seedVisit(UUID user, UUID place, Instant at) {
        OffsetDateTime time = OffsetDateTime.ofInstant(at, ZoneOffset.UTC);
        jdbc.update("""
                INSERT INTO checkin (id, user_id, place_id, client_request_id, device_lat, device_lng, device_accuracy_m,
                                     device_mocked, distance_m, scoring_eligible, created_at)
                VALUES (?, ?, ?, ?, 0, 0, 5, false, 0, true, ?)""", UUID.randomUUID(), user, place, UUID.randomUUID(), time);
        jdbc.update("""
                INSERT INTO user_place_visit (user_id, place_id, visit_count, first_visit_at, last_visit_at)
                VALUES (?, ?, 1, ?, ?)
                ON CONFLICT (user_id, place_id) DO UPDATE SET visit_count = user_place_visit.visit_count + 1,
                                                              last_visit_at = EXCLUDED.last_visit_at""", user, place, time, time);
    }

    private void categorizeAll(Map<UUID, String> categories) {
        categories.forEach((place, category) -> jdbc.update("UPDATE place SET category_code = ? WHERE id = ?", category, place));
    }

    // ---- STA-2 and the plain figures ----------------------------------------------------------------

    @Test
    void tenCheckInsAtOnePlaceAreTenCheckInsAndOneUniquePlace_STA2() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        for (int day = 1; day <= 10; day++) {
            checkInAt(user, place, "2026-03-%02dT10:00:00Z".formatted(day));
        }

        GraphQlResponse response = own(user);

        assertThat((Integer) response.path("$.data.userStatistics.totalCheckIns")).isEqualTo(10);
        assertThat((Integer) response.path("$.data.userStatistics.uniquePlaces")).isEqualTo(1);
        assertThat((Integer) response.path("$.data.userStatistics.mostVisitedPlace.visitCount")).isEqualTo(10);
        assertThat((Integer) response.path("$.data.userStatistics.mostVisitedCity.visitCount")).isEqualTo(10);
        assertThat((Integer) response.path("$.data.userStatistics.longestStreakDays")).isEqualTo(10);
    }

    @Test
    void aNewUserHasZeroFiguresAndNoMostVisited_BR21_1() {
        TestUser user = createSignedInUser();

        GraphQlResponse response = own(user);

        assertThat((Integer) response.path("$.data.userStatistics.totalCheckIns")).isZero();
        assertThat((Integer) response.path("$.data.userStatistics.longestStreakDays")).isZero();
        assertThat((Integer) response.path("$.data.userStatistics.monthlyPoints")).isZero();
        assertThat((Object) response.path("$.data.userStatistics.mostVisitedPlace")).isNull();
        assertThat((Object) response.path("$.data.userStatistics.mostVisitedCity")).isNull();
        assertThat((List<?>) response.path("$.data.userStatistics.categoryDistribution")).isEmpty();
        assertThat((Integer) response.path("$.data.userStatistics.provinces.visited")).isZero();
        assertThat((Integer) response.path("$.data.userStatistics.provinces.total")).isEqualTo(81);
        assertThat((List<?>) response.path("$.data.userStatistics.provinces.visitedCodes")).isEmpty();
        assertThat((String) response.path("$.data.userStatistics.month")).isEqualTo("2026-01");
    }

    @Test
    void theFiguresEqualTheProfileCountersOfTheSameUser_BR21_2() {
        TestUser user = createSignedInUser();
        UUID istanbul = placeIstanbul();
        UUID ankara = placeAnkara();
        UUID berlin = placeBerlin();
        checkInAt(user, istanbul, "2026-03-01T10:00:00Z");
        checkInAt(user, istanbul, "2026-03-02T10:00:00Z");
        checkInAt(user, ankara, "2026-03-03T10:00:00Z");
        checkInAt(user, berlin, "2026-03-04T10:00:00Z");
        // The completed-challenge counter is arranged; the badge and point counters came with the check-ins.
        jdbc.update("UPDATE user_stats SET challenge_completed_count = 2 WHERE user_id = ?", user.id());

        GraphQlResponse statistics = own(user);
        GraphQlResponse profile = graphql("""
                query($u: ID!) { user(id: $u) { checkInsCount uniquePlacesCount earnedBadgesCount totalPoints } }""",
                Map.of("u", user.id().toString()), token(user));

        assertThat((Integer) statistics.path("$.data.userStatistics.totalCheckIns"))
                .isEqualTo(profile.<Integer>path("$.data.user.checkInsCount")).isEqualTo(4);
        assertThat((Integer) statistics.path("$.data.userStatistics.uniquePlaces"))
                .isEqualTo(profile.<Integer>path("$.data.user.uniquePlacesCount")).isEqualTo(3);
        assertThat((Integer) statistics.path("$.data.userStatistics.badgesEarned"))
                .isEqualTo(profile.<Integer>path("$.data.user.earnedBadgesCount"));
        assertThat((Integer) statistics.path("$.data.userStatistics.totalPoints"))
                .isEqualTo(profile.<Integer>path("$.data.user.totalPoints")).isPositive();
        Map<String, Object> row = stats(user.id());
        assertThat((Integer) statistics.path("$.data.userStatistics.citiesVisited")).isEqualTo(row.get("city_count")).isEqualTo(3);
        assertThat((Integer) statistics.path("$.data.userStatistics.countriesVisited")).isEqualTo(row.get("country_count")).isEqualTo(2);
        assertThat((Integer) statistics.path("$.data.userStatistics.challengesCompleted")).isEqualTo(2);
    }

    @Test
    void nonScoringAndFlaggedCheckInsCountAsTravel_BR21_2() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        checkInAt(user, place, "2026-03-01T10:00:00Z");
        // Inside the same-place cooldown: saved, not scoring (BR-3.8). At a mocked position: saved, flagged (BR-3.10).
        clock.advance(Duration.ofMinutes(5));
        createOk(user, place);
        Map<String, Object> mocked = input(place);
        double[] position = positionOf(place);
        mocked.put("position", position(position[0], position[1], 10.0, true));
        createOk(user, mocked);

        GraphQlResponse response = own(user);

        assertThat(rows("SELECT count(*) FROM checkin WHERE user_id = ? AND NOT scoring_eligible", user.id())).isEqualTo(2);
        assertThat((Integer) response.path("$.data.userStatistics.totalCheckIns")).isEqualTo(3);
        assertThat((Integer) response.path("$.data.userStatistics.mostVisitedPlace.visitCount")).isEqualTo(3);
    }

    // ---- monthly points -------------------------------------------------------------------------------

    @Test
    void monthlyPointsAreThoseOfTheCurrentAppMonthAndAreZeroInANewMonth_BR21_1() {
        TestUser user = createSignedInUser();
        checkInAt(user, placeIstanbul(), "2026-01-20T10:00:00Z");
        int january = jdbc.queryForObject("SELECT points FROM user_monthly_points WHERE user_id = ? AND month = '2026-01'",
                Integer.class, user.id());

        GraphQlResponse inJanuary = own(user);
        at("2026-02-03T10:00:00Z");
        GraphQlResponse inFebruary = own(user);

        assertThat(january).isPositive();
        assertThat((String) inJanuary.path("$.data.userStatistics.month")).isEqualTo("2026-01");
        assertThat((Integer) inJanuary.path("$.data.userStatistics.monthlyPoints")).isEqualTo(january);
        assertThat((String) inFebruary.path("$.data.userStatistics.month")).isEqualTo("2026-02");
        assertThat((Integer) inFebruary.path("$.data.userStatistics.monthlyPoints")).isZero();
        assertThat((Integer) inFebruary.path("$.data.userStatistics.totalPoints")).isEqualTo(january);
    }

    @Test
    void theMonthChangesAtMidnightOfTheAppTimeZoneNotOfUtc_BR1_2() {
        TestUser user = createSignedInUser();
        at("2026-01-31T20:59:00Z");
        String before = own(user).path("$.data.userStatistics.month");
        at("2026-01-31T21:00:00Z");
        String after = own(user).path("$.data.userStatistics.month");

        assertThat(before).isEqualTo("2026-01");
        assertThat(after).isEqualTo("2026-02");
    }

    // ---- the streak -----------------------------------------------------------------------------------

    @Test
    void aRunCrossingAMonthBoundaryIsOneRun_BR21_1() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        checkInAt(user, place, "2026-03-30T10:00:00Z");
        checkInAt(user, place, "2026-03-31T10:00:00Z");
        checkInAt(user, place, "2026-04-01T10:00:00Z");
        checkInAt(user, place, "2026-04-02T10:00:00Z");

        assertThat(streak(user)).isEqualTo(4);
    }

    @Test
    void aRunCrossingAYearBoundaryIsOneRun_BR21_1() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        checkInAt(user, place, "2025-12-30T10:00:00Z");
        checkInAt(user, place, "2025-12-31T10:00:00Z");
        checkInAt(user, place, "2026-01-01T10:00:00Z");

        assertThat(streak(user)).isEqualTo(3);
    }

    @Test
    void aDayIsACalendarDayOfTheAppTimeZone_20h59AndAt21hUtcAreDifferentDaysInTurkey_BR1_2() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        checkInAt(user, place, "2026-03-10T20:59:00Z");
        assertThat(streak(user)).isEqualTo(1);

        // 21:00 UTC is 00:00 of the next day in Istanbul (UTC+3): the second check-in is on a new day.
        checkInAt(user, place, "2026-03-10T21:00:00Z");
        assertThat(streak(user)).isEqualTo(2);
    }

    @Test
    void twoCheckInsInTheLastUtcHoursBeforeLocalMidnightAreOneDay_BR1_2() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        checkInAt(user, place, "2026-03-10T20:00:00Z");
        checkInAt(user, place, "2026-03-10T20:59:00Z");

        assertThat(streak(user)).isEqualTo(1);
    }

    @Test
    void severalCheckInsOnOneDayCountOnce_BR21_1() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        checkInAt(user, place, "2026-03-10T06:00:00Z");
        checkInAt(user, place, "2026-03-10T09:00:00Z");
        checkInAt(user, place, "2026-03-10T12:00:00Z");
        checkInAt(user, place, "2026-03-11T06:00:00Z");

        GraphQlResponse response = own(user);

        assertThat((Integer) response.path("$.data.userStatistics.totalCheckIns")).isEqualTo(4);
        assertThat((Integer) response.path("$.data.userStatistics.longestStreakDays")).isEqualTo(2);
    }

    @Test
    void aGapBreaksTheRun_BR21_1() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        checkInAt(user, place, "2026-03-01T10:00:00Z");
        checkInAt(user, place, "2026-03-02T10:00:00Z");
        checkInAt(user, place, "2026-03-04T10:00:00Z");

        assertThat(streak(user)).isEqualTo(2);
    }

    @Test
    void theLongestRunIsReturnedWhenItIsNotTheLatestRun_BR21_1() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        for (String day : List.of("2026-02-01", "2026-02-02", "2026-02-03", "2026-02-04", "2026-02-10", "2026-02-11", "2026-02-20")) {
            checkInAt(user, place, day + "T10:00:00Z");
        }

        assertThat(streak(user)).isEqualTo(4);
    }

    @Test
    void deletingACheckInInTheMiddleOfARunSplitsIt_BR6() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        List<UUID> ids = new ArrayList<>();
        for (int day = 1; day <= 5; day++) {
            ids.add(checkInAt(user, place, "2026-03-%02dT10:00:00Z".formatted(day)));
        }
        assertThat(streak(user)).isEqualTo(5);

        GraphQlResponse deleted = delete(user, ids.get(2));

        assertThat(deleted.value("$.errors")).as(deleted.body()).isNull();
        assertThat(streak(user)).isEqualTo(2);
        assertThat((Integer) own(user).path("$.data.userStatistics.totalCheckIns")).isEqualTo(4);
    }

    @Test
    void deletingOneOfTwoCheckInsOfTheSameDayKeepsTheDay_BR6() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        checkInAt(user, place, "2026-03-01T10:00:00Z");
        UUID second = checkInAt(user, place, "2026-03-01T14:00:00Z");
        checkInAt(user, place, "2026-03-02T10:00:00Z");

        delete(user, second);

        assertThat(streak(user)).isEqualTo(2);
    }

    // ---- most visited place and city -------------------------------------------------------------------

    @Test
    void theMostVisitedPlaceHasTheMostCheckIns_BR21_1() {
        TestUser user = createSignedInUser();
        UUID istanbul = placeIstanbul();
        UUID ankara = placeAnkara();
        checkInAt(user, istanbul, "2026-03-01T10:00:00Z");
        checkInAt(user, ankara, "2026-03-02T10:00:00Z");
        checkInAt(user, ankara, "2026-03-03T10:00:00Z");
        checkInAt(user, istanbul, "2026-03-04T10:00:00Z");
        checkInAt(user, ankara, "2026-03-05T10:00:00Z");

        GraphQlResponse response = own(user);

        assertThat((String) response.path("$.data.userStatistics.mostVisitedPlace.place.id")).isEqualTo(ankara.toString());
        assertThat((Integer) response.path("$.data.userStatistics.mostVisitedPlace.visitCount")).isEqualTo(3);
    }

    @Test
    void aTieOfPlacesGoesToTheLaterLastVisit_BR21_1() {
        TestUser user = createSignedInUser();
        UUID istanbul = placeIstanbul();
        UUID ankara = placeAnkara();
        checkInAt(user, ankara, "2026-03-01T10:00:00Z");
        checkInAt(user, istanbul, "2026-03-02T10:00:00Z");
        checkInAt(user, ankara, "2026-03-03T10:00:00Z");
        checkInAt(user, istanbul, "2026-03-04T10:00:00Z");

        GraphQlResponse response = own(user);

        assertThat((String) response.path("$.data.userStatistics.mostVisitedPlace.place.id")).isEqualTo(istanbul.toString());
    }

    /**
     * Both places were last visited at the same instant, so the lower place id decides. The ids are chosen so that PostgreSQL's order of
     * {@code uuid} (unsigned bytes: 0x00 before 0xff) and {@code UUID.compareTo} (signed halves: 0xff before 0x00) disagree; the
     * contract is the database order, the order of the lower-case canonical text.
     */
    @Test
    void aTieOfPlaceAndLastVisitGoesToTheLowerPlaceIdInTheDatabaseOrder_BR21_1() {
        TestUser user = createSignedInUser();
        UUID low = placeWith(UUID.fromString("00000000-0000-4000-8000-0000000000aa"), ISTANBUL_LAT, ISTANBUL_LNG);
        UUID high = placeWith(UUID.fromString("ffffffff-ffff-4fff-8fff-ffffffffffff"), ISTANBUL_LAT + 0.01, ISTANBUL_LNG);
        assertThat(high.compareTo(low)).as("Java orders the high id first").isNegative();
        at("2026-03-01T10:00:00Z");
        createOk(user, high);
        createOk(user, low);

        GraphQlResponse response = own(user);

        assertThat((String) response.path("$.data.userStatistics.mostVisitedPlace.place.id")).isEqualTo(low.toString());
    }

    @Test
    void theMostVisitedCityCountsCheckInsOfAllItsPlaces_BR21_1_BR1_3() {
        TestUser user = createSignedInUser();
        UUID istanbul = placeIstanbul();
        UUID north = placeNorth();
        UUID ankara = placeAnkara();
        checkInAt(user, ankara, "2026-03-01T10:00:00Z");
        checkInAt(user, ankara, "2026-03-02T10:00:00Z");
        checkInAt(user, istanbul, "2026-03-03T10:00:00Z");
        checkInAt(user, north, "2026-03-04T10:00:00Z");
        checkInAt(user, north, "2026-03-05T10:00:00Z");

        GraphQlResponse response = own(user);

        assertThat((String) response.path("$.data.userStatistics.mostVisitedCity.key")).isEqualTo("34");
        assertThat((String) response.path("$.data.userStatistics.mostVisitedCity.provinceCode")).isEqualTo("34");
        assertThat((String) response.path("$.data.userStatistics.mostVisitedCity.countryCode")).isEqualTo("TR");
        assertThat((Integer) response.path("$.data.userStatistics.mostVisitedCity.visitCount")).isEqualTo(3);
        // The single most visited place is a different question: Ankara and the north place have 2 each, the later one wins.
        assertThat((String) response.path("$.data.userStatistics.mostVisitedPlace.place.id")).isEqualTo(north.toString());
    }

    @Test
    void aTieOfCitiesGoesToTheMoreRecentLastVisitInTheCity_BR21_1() {
        TestUser user = createSignedInUser();
        UUID istanbul = placeIstanbul();
        UUID ankara = placeAnkara();
        checkInAt(user, istanbul, "2026-03-01T10:00:00Z");
        checkInAt(user, ankara, "2026-03-02T10:00:00Z");
        checkInAt(user, istanbul, "2026-03-03T10:00:00Z");
        checkInAt(user, ankara, "2026-03-04T10:00:00Z");

        GraphQlResponse response = own(user);

        assertThat((String) response.path("$.data.userStatistics.mostVisitedCity.key")).isEqualTo("06");
        assertThat((Integer) response.path("$.data.userStatistics.mostVisitedCity.visitCount")).isEqualTo(2);
    }

    @Test
    void aTieOfCitiesAndLastVisitGoesToTheLowerKey_BR21_1() {
        TestUser user = createSignedInUser();
        UUID istanbul = placeIstanbul();
        UUID ankara = placeAnkara();
        UUID berlin = placeBerlin();
        at("2026-03-01T10:00:00Z");
        createOk(user, istanbul);
        createOk(user, berlin);
        createOk(user, ankara);

        GraphQlResponse response = own(user);

        // Keys '06', '34' and 'DE:Berlin' in byte order: the plate code of Ankara is the lowest.
        assertThat((String) response.path("$.data.userStatistics.mostVisitedCity.key")).isEqualTo("06");
        assertThat((Integer) response.path("$.data.userStatistics.citiesVisited")).isEqualTo(3);
    }

    @Test
    void aCityOutsideTurkeyIsNamedByItsFirstLevelAreaAndCountry_BR1_3() {
        TestUser user = createSignedInUser();
        UUID berlin = placeBerlin();
        checkInAt(user, berlin, "2026-03-01T10:00:00Z");
        checkInAt(user, berlin, "2026-03-02T10:00:00Z");

        GraphQlResponse response = own(user);

        assertThat((String) response.path("$.data.userStatistics.mostVisitedCity.key")).isEqualTo("DE:Berlin");
        assertThat((String) response.path("$.data.userStatistics.mostVisitedCity.name")).isEqualTo("Berlin");
        assertThat((Object) response.path("$.data.userStatistics.mostVisitedCity.provinceCode")).isNull();
        assertThat((String) response.path("$.data.userStatistics.mostVisitedCity.countryCode")).isEqualTo("DE");
    }

    @Test
    void aPlaceWithoutACityIsNeverTheMostVisitedCity_BR1_3() {
        TestUser user = createSignedInUser();
        UUID noProvince = place("No province " + UUID.randomUUID(), ISTANBUL_LAT, ISTANBUL_LNG, "TR", "Istanbul", null, null);
        for (int day = 1; day <= 5; day++) {
            checkInAt(user, noProvince, "2026-03-%02dT10:00:00Z".formatted(day));
        }

        GraphQlResponse alone = own(user);

        assertThat((Object) alone.path("$.data.userStatistics.mostVisitedCity")).isNull();
        assertThat((Integer) alone.path("$.data.userStatistics.citiesVisited")).isZero();
        assertThat((Integer) alone.path("$.data.userStatistics.mostVisitedPlace.visitCount")).isEqualTo(5);

        checkInAt(user, placeAnkara(), "2026-03-06T10:00:00Z");

        GraphQlResponse withCity = own(user);

        assertThat((String) withCity.path("$.data.userStatistics.mostVisitedCity.key")).isEqualTo("06");
        assertThat((Integer) withCity.path("$.data.userStatistics.mostVisitedCity.visitCount")).isEqualTo(1);
    }

    // ---- categories -------------------------------------------------------------------------------------

    @Test
    void categoriesAreCountedInDistinctPlacesLargestFirstThenByCode_BR21_1() {
        TestUser user = createSignedInUser();
        UUID museum1 = categorized("MUSEUM", 41.00, 29.00);
        UUID museum2 = categorized("MUSEUM", 41.01, 29.00);
        UUID cafe1 = categorized("CAFE", 41.02, 29.00);
        UUID park1 = categorized("PARK", 41.03, 29.00);
        UUID hotel1 = categorized("HOTEL", 41.04, 29.00);
        UUID hotel2 = categorized("HOTEL", 41.05, 29.00);
        categorized("AIRPORT", 41.06, 29.00);
        // The first museum is visited three times (one place, counted once); the cafe and the park tie at one place.
        for (UUID visited : List.of(museum1, museum1, museum1, museum2, cafe1, park1, hotel1, hotel2)) {
            clock.advance(Duration.ofHours(30));
            createOk(user, visited);
        }

        GraphQlResponse response = own(user);

        List<String> codes = response.path("$.data.userStatistics.categoryDistribution[*].category.code");
        List<Integer> counts = response.path("$.data.userStatistics.categoryDistribution[*].placesCount");
        assertThat(codes).as("AIRPORT has no visit and is left out; ties by code").containsExactly("HOTEL", "MUSEUM", "CAFE", "PARK");
        assertThat(counts).containsExactly(2, 2, 1, 1);
        assertThat((String) response.path("$.data.userStatistics.categoryDistribution[1].category.iconKey")).isEqualTo("museum");
        assertThat((String) response.path("$.data.userStatistics.categoryDistribution[1].category.name")).isNotBlank();
    }

    // ---- provinces ----------------------------------------------------------------------------------------

    @Test
    void aPartialSetOfProvincesIsReportedAndAForeignPlaceIsNotCounted_STA3() {
        TestUser user = createSignedInUser();
        checkInAt(user, placeIstanbul(), "2026-03-01T10:00:00Z");
        checkInAt(user, placeAnkara(), "2026-03-02T10:00:00Z");
        checkInAt(user, placeBerlin(), "2026-03-03T10:00:00Z");
        // A foreign place that carries a plate code by mistake is still not a province of Turkey.
        UUID odd = place("Odd " + UUID.randomUUID(), 48.8566, 2.3522, "FR", "Ile-de-France", "35", null);
        checkInAt(user, odd, "2026-03-04T10:00:00Z");

        GraphQlResponse response = own(user);

        assertThat((Integer) response.path("$.data.userStatistics.provinces.visited")).isEqualTo(2);
        assertThat((Integer) response.path("$.data.userStatistics.provinces.total")).isEqualTo(81);
        assertThat(response.<List<String>>path("$.data.userStatistics.provinces.visitedCodes")).containsExactly("06", "34");
    }

    @Test
    void allEightyOneProvincesGiveEightyOneOfEightyOneInAscendingOrder_STA3() {
        TestUser user = createSignedInUser();
        Instant base = Instant.parse("2026-03-01T10:00:00Z");
        List<String> expected = new ArrayList<>();
        // Inserted in descending order so that the answer's order is the query's, not the insertion's.
        for (int code = 81; code >= 1; code--) {
            String plate = "%02d".formatted(code);
            expected.add(0, plate);
            UUID place = place("Province " + plate, 39.0 + code / 100.0, 30.0, "TR", "Province " + plate, plate, null);
            seedVisit(user.id(), place, base.plus(Duration.ofMinutes(81 - code)));
        }

        GraphQlResponse response = own(user);

        assertThat((Integer) response.path("$.data.userStatistics.provinces.visited")).isEqualTo(81);
        assertThat((Integer) response.path("$.data.userStatistics.provinces.total")).isEqualTo(81);
        assertThat(response.<List<String>>path("$.data.userStatistics.provinces.visitedCodes")).containsExactlyElementsOf(expected);
        assertThat(expected.get(0)).isEqualTo("01");
        assertThat(expected.get(80)).isEqualTo("81");
    }

    @Test
    void theProvinceTotalIsTheNumberOfSeededProvinceRows_STA3() {
        TestUser user = createSignedInUser();
        int rows = rows("SELECT count(*) FROM province");

        GraphQlResponse response = own(user);

        assertThat((Integer) response.path("$.data.userStatistics.provinces.total")).isEqualTo(rows).isEqualTo(81);
    }

    // ---- deletion -------------------------------------------------------------------------------------------

    @Test
    void afterADeletionEveryFigureReflectsIt_BR6() {
        TestUser user = createSignedInUser();
        UUID istanbul = placeIstanbul();
        UUID ankara = placeAnkara();
        UUID berlin = placeBerlin();
        categorizeAll(Map.of(istanbul, "MUSEUM", ankara, "CAFE", berlin, "CAFE"));
        checkInAt(user, istanbul, "2026-03-01T10:00:00Z");
        checkInAt(user, istanbul, "2026-03-02T10:00:00Z");
        UUID ankaraFirst = checkInAt(user, ankara, "2026-03-03T10:00:00Z");
        UUID ankaraSecond = checkInAt(user, ankara, "2026-03-04T10:00:00Z");
        checkInAt(user, ankara, "2026-03-05T10:00:00Z");
        checkInAt(user, berlin, "2026-03-06T10:00:00Z");
        GraphQlResponse before = own(user);
        assertThat((String) before.path("$.data.userStatistics.mostVisitedPlace.place.id")).isEqualTo(ankara.toString());
        assertThat((String) before.path("$.data.userStatistics.mostVisitedCity.key")).isEqualTo("06");
        assertThat((Integer) before.path("$.data.userStatistics.longestStreakDays")).isEqualTo(6);

        delete(user, ankaraFirst);
        delete(user, ankaraSecond);
        GraphQlResponse afterTwo = own(user);

        // Istanbul has 2 check-ins and Ankara 1 now; the run is broken between the 2nd and the 5th of March.
        assertThat((Integer) afterTwo.path("$.data.userStatistics.totalCheckIns")).isEqualTo(4);
        assertThat((String) afterTwo.path("$.data.userStatistics.mostVisitedPlace.place.id")).isEqualTo(istanbul.toString());
        assertThat((String) afterTwo.path("$.data.userStatistics.mostVisitedCity.key")).isEqualTo("34");
        assertThat((Integer) afterTwo.path("$.data.userStatistics.longestStreakDays")).isEqualTo(2);

        // The last Ankara check-in goes: the place, the city, the province and its category count disappear.
        UUID last = UUID.fromString(jdbc.queryForObject(
                "SELECT id::text FROM checkin WHERE user_id = ? AND place_id = ? AND deleted_at IS NULL", String.class, user.id(), ankara));
        delete(user, last);
        GraphQlResponse after = own(user);

        assertThat((Integer) after.path("$.data.userStatistics.totalCheckIns")).isEqualTo(3);
        assertThat((Integer) after.path("$.data.userStatistics.uniquePlaces")).isEqualTo(2);
        assertThat((Integer) after.path("$.data.userStatistics.citiesVisited")).isEqualTo(2);
        assertThat((Integer) after.path("$.data.userStatistics.countriesVisited")).isEqualTo(2);
        assertThat(after.<List<String>>path("$.data.userStatistics.provinces.visitedCodes")).containsExactly("34");
        assertThat(after.<List<String>>path("$.data.userStatistics.categoryDistribution[*].category.code"))
                .containsExactly("CAFE", "MUSEUM");
        assertThat((Integer) after.path("$.data.userStatistics.longestStreakDays")).isEqualTo(2);
    }

    @Test
    void pointsFollowTheReversalAndBadgesAndChallengesStayAfterADeletion_BR6() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        UUID checkIn = checkInAt(user, place, "2026-03-01T10:00:00Z");
        GraphQlResponse before = own(user);
        int badges = before.path("$.data.userStatistics.badgesEarned");
        assertThat((Integer) before.path("$.data.userStatistics.totalPoints")).isPositive();
        jdbc.update("UPDATE user_stats SET challenge_completed_count = 1 WHERE user_id = ?", user.id());

        delete(user, checkIn);
        GraphQlResponse after = own(user);

        // The reversal takes back the check-in's points; badge rewards stay with their badges (never revoked, BR-6.5).
        int ledger = rows("SELECT COALESCE(sum(amount), 0) FROM point_transaction WHERE user_id = ?", user.id());
        assertThat((Integer) after.path("$.data.userStatistics.totalPoints")).isEqualTo(ledger);
        assertThat((Integer) after.path("$.data.userStatistics.totalPoints")).isLessThan(before.<Integer>path("$.data.userStatistics.totalPoints"));
        assertThat((Integer) after.path("$.data.userStatistics.badgesEarned")).isEqualTo(badges);
        assertThat((Integer) after.path("$.data.userStatistics.challengesCompleted")).isEqualTo(1);
        assertThat((Integer) after.path("$.data.userStatistics.totalCheckIns")).isZero();
        assertThat((Object) after.path("$.data.userStatistics.mostVisitedPlace")).isNull();
        assertThat((Object) after.path("$.data.userStatistics.mostVisitedCity")).isNull();
        assertThat((Integer) after.path("$.data.userStatistics.longestStreakDays")).isZero();
        assertThat((Integer) after.path("$.data.userStatistics.provinces.visited")).isZero();
    }

    // ---- privacy --------------------------------------------------------------------------------------------

    private void makePrivate(TestUser user) {
        jdbc.update("UPDATE user_profile SET is_private = true WHERE user_id = ?", user.id());
    }

    private void follow(TestUser follower, TestUser followee) {
        jdbc.update("INSERT INTO user_follow (follower_id, followee_id, created_at) VALUES (?, ?, now())", follower.id(), followee.id());
    }

    private void block(TestUser blocker, TestUser blocked) {
        jdbc.update("INSERT INTO user_block (blocker_id, blocked_id, created_at) VALUES (?, ?, now())", blocker.id(), blocked.id());
    }

    private TestUser traveler() {
        TestUser user = createSignedInUser();
        checkInAt(user, placeIstanbul(), "2026-03-01T10:00:00Z");
        return user;
    }

    @Test
    void anyoneSeesThePublicStatisticsOfAnotherUser_BR12_7() {
        TestUser owner = traveler();
        TestUser viewer = createSignedInUser();

        GraphQlResponse response = stats(viewer, owner.id());

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat((Integer) response.path("$.data.userStatistics.totalCheckIns")).isEqualTo(1);
    }

    @Test
    void thePrivateStatisticsAreNullForAStrangerAndNeverAnError_BR12_7() {
        TestUser owner = traveler();
        makePrivate(owner);
        TestUser stranger = createSignedInUser();

        GraphQlResponse response = stats(stranger, owner.id());

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat((Object) response.path("$.data.userStatistics")).isNull();
    }

    @Test
    void aPendingRequestDoesNotUnlockPrivateStatistics_BR12_7() {
        TestUser owner = traveler();
        makePrivate(owner);
        TestUser requester = createSignedInUser();
        jdbc.update("INSERT INTO follow_request (requester_id, target_id, created_at) VALUES (?, ?, now())", requester.id(), owner.id());

        GraphQlResponse response = stats(requester, owner.id());

        assertThat((Object) response.path("$.data.userStatistics")).isNull();
    }

    @Test
    void anApprovedFollowerSeesThePrivateStatistics_BR12_7() {
        TestUser owner = traveler();
        makePrivate(owner);
        TestUser follower = createSignedInUser();
        follow(follower, owner);

        GraphQlResponse response = stats(follower, owner.id());

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat((Integer) response.path("$.data.userStatistics.totalCheckIns")).isEqualTo(1);
    }

    @Test
    void theOwnStatisticsAreAlwaysReturnedEvenForAPrivateAccount_BR12_7() {
        TestUser owner = traveler();
        makePrivate(owner);

        GraphQlResponse response = stats(owner, owner.id());

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat((Integer) response.path("$.data.userStatistics.totalCheckIns")).isEqualTo(1);
    }

    @Test
    void aUserBlockedInEitherDirectionIsNotFound_BR12_7() {
        TestUser owner = traveler();
        TestUser blocker = createSignedInUser();
        TestUser blocked = createSignedInUser();
        block(blocker, owner);
        block(owner, blocked);

        assertThat(stats(blocker, owner.id()).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(stats(blocked, owner.id()).errorCode()).isEqualTo("NOT_FOUND");
    }

    @Test
    void aSuspendedUserIsNotFound_BR12_7() {
        TestUser owner = traveler();
        TestUser viewer = createSignedInUser();
        jdbc.update("UPDATE user_account SET suspended_at = now() WHERE id = ?", owner.id());

        assertThat(stats(viewer, owner.id()).errorCode()).isEqualTo("NOT_FOUND");
    }

    @Test
    void anUnknownUserIsNotFoundAndAMalformedIdIsAValidationError_BR12_7() {
        TestUser viewer = createSignedInUser();

        assertThat(stats(viewer, UUID.randomUUID()).errorCode()).isEqualTo("NOT_FOUND");
        GraphQlResponse malformed = stats(viewer, "not-a-uuid");
        assertThat(malformed.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(malformed.<List<Map<String, String>>>path("$.errors[0].extensions.fields"))
                .extracting(f -> f.get("field")).containsExactly("userId");
    }

    @Test
    void anAnonymousCallerIsUnauthenticated() {
        TestUser owner = traveler();

        GraphQlResponse response = graphql("{ userStatistics(userId: \"%s\") { totalCheckIns } }".formatted(owner.id()));

        assertThat(response.errorCode()).isEqualTo("UNAUTHENTICATED");
    }
}
