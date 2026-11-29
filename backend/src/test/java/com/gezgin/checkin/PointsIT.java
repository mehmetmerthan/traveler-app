package com.gezgin.checkin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gezgin.common.settings.Settings;
import com.gezgin.gamification.PointLedger;
import com.gezgin.gamification.PointSourceType;
import com.gezgin.support.GraphQlResponse;
import graphql.schema.GraphQLArgument;
import graphql.schema.GraphQLFieldDefinition;
import graphql.schema.GraphQLInputObjectField;
import graphql.schema.GraphQLInputObjectType;
import graphql.schema.GraphQLNamedType;
import graphql.schema.GraphQLType;
import graphql.schema.GraphQLTypeUtil;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.graphql.execution.GraphQlSource;

/**
 * The points engine (P5-02): BR-4 awards, the ledger and its totals, BR-5 result, BR-6.3 and BR-6.4 reversals, BR-22.4
 * concurrency, the award API for badges and challenges and the point history.
 */
class PointsIT extends CheckInTestBase {

    @Autowired
    PointLedger ledger;

    @Autowired
    GraphQlSource graphQlSource;

    @BeforeEach
    void relaxRateLimits() {
        // The points engine is tested alone; the points of badges are the badge engine's (BadgesIT).
        jdbc.update("UPDATE badge SET active = FALSE");
        settings.set(Settings.CHECKIN_MAX_PER_HOUR, 100, null);
        settings.set(Settings.CHECKIN_MAX_PER_DAY, 100, null);
    }

    // ---- helpers ----------------------------------------------------------------------------------

    private GraphQlResponse ok(GraphQlResponse response) {
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        return response;
    }

    /** reason to amount of the result's breakdown, in the order of the response. */
    private Map<String, Integer> lines(GraphQlResponse response) {
        List<String> reasons = response.path("$.data.createCheckIn.points.lines[*].reason");
        List<Integer> amounts = response.path("$.data.createCheckIn.points.lines[*].amount");
        Map<String, Integer> lines = new LinkedHashMap<>();
        for (int i = 0; i < reasons.size(); i++) {
            lines.put(reasons.get(i), amounts.get(i));
        }
        return lines;
    }

    private int total(GraphQlResponse response) {
        return response.path("$.data.createCheckIn.points.total");
    }

    private GraphQlResponse createOkResponse(TestUser user, Map<String, Object> input) {
        return ok(create(user, input));
    }

    private Map<String, Object> withPhoto(TestUser user, Map<String, Object> input) {
        input.put("mediaIds", List.of(idOf(uploadJpeg(token(user))).toString()));
        return input;
    }

    private List<Map<String, Object>> ledgerRows(UUID userId) {
        return jdbc.queryForList("""
                SELECT reason, amount, source_type, source_id, month, affects_month, reverses_id
                  FROM point_transaction WHERE user_id = ? ORDER BY created_at, reason, source_id""", userId);
    }

    private List<String> reasons(UUID userId, boolean reversals) {
        return jdbc.queryForList("SELECT reason FROM point_transaction WHERE user_id = ? AND (reason = 'REVERSAL') = ?"
                + " ORDER BY reason", String.class, userId, reversals);
    }

    private long total(UUID userId) {
        return jdbc.queryForObject("SELECT total_points FROM user_stats WHERE user_id = ?", Long.class, userId);
    }

    /** BR-4.2, BR-4.7: the total is the ledger sum and each monthly total is the sum of the rows that changed it. */
    private void assertTotalsMatchTheLedger(UUID userId) {
        long sum = jdbc.queryForObject("SELECT COALESCE(sum(amount), 0) FROM point_transaction WHERE user_id = ?",
                Long.class, userId);
        assertThat(total(userId)).as("total_points equals the ledger sum").isEqualTo(sum);
        Map<String, Long> derived = new LinkedHashMap<>();
        jdbc.query("""
                SELECT affects_month, sum(amount) AS points FROM point_transaction
                 WHERE user_id = ? AND affects_month IS NOT NULL GROUP BY affects_month ORDER BY affects_month""",
                rs -> {
                    derived.put(rs.getString(1), rs.getLong(2));
                }, userId);
        Map<String, Long> stored = new LinkedHashMap<>();
        jdbc.query("SELECT month, points FROM user_monthly_points WHERE user_id = ? ORDER BY month", rs -> {
            stored.put(rs.getString(1), rs.getLong(2));
        }, userId);
        assertThat(stored).as("monthly points equal the ledger by affected month").isEqualTo(derived);
        assertThat(jdbc.queryForObject("SELECT points_last_changed_at IS NOT NULL FROM user_stats WHERE user_id = ?",
                Boolean.class, userId)).isEqualTo(sum != 0 || !derived.isEmpty());
    }

    // ---- BR-4.4: each award alone and combined -----------------------------------------------------

    @Test
    void aFirstCheckInEarnsBaseAndEveryFirstVisitBonus_BR4_4() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();

        GraphQlResponse response = createOkResponse(user, input(place));

        assertThat(lines(response)).containsExactly(
                Map.entry("CHECKIN_BASE", 10), Map.entry("FIRST_VISIT_PLACE", 15), Map.entry("FIRST_VISIT_CITY", 50),
                Map.entry("FIRST_VISIT_COUNTRY", 100));
        assertThat(total(response)).isEqualTo(175);
        assertThat((Integer) response.path("$.data.createCheckIn.user.totalPoints")).isEqualTo(175);
        String checkIn = response.path("$.data.createCheckIn.checkIn.id");
        assertThat(ledgerRows(user.id())).extracting(r -> r.get("reason") + "/" + r.get("source_type") + "/"
                + r.get("source_id")).containsExactlyInAnyOrder(
                "CHECKIN_BASE/CHECKIN/" + checkIn, "FIRST_VISIT_PLACE/PLACE/1:" + place, "FIRST_VISIT_CITY/CITY/1:34",
                "FIRST_VISIT_COUNTRY/COUNTRY/1:TR");
        assertThat(ledgerRows(user.id())).extracting(r -> r.get("month")).containsOnly("2026-01");
        assertTotalsMatchTheLedger(user.id());
    }

    @Test
    void thePhotoBonusIsEarnedWithAtLeastOnePhotoAtCreation_BR4_4() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();

        GraphQlResponse withPhoto = createOkResponse(user, withPhoto(user, input(place)));
        clock.advance(Duration.ofHours(13));
        GraphQlResponse without = createOkResponse(user, input(place));

        assertThat(lines(withPhoto)).containsEntry("CHECKIN_WITH_PHOTO", 5).containsEntry("CHECKIN_BASE", 10);
        assertThat(total(withPhoto)).isEqualTo(180);
        assertThat(lines(without)).containsExactly(Map.entry("CHECKIN_BASE", 10));
        assertTotalsMatchTheLedger(user.id());
    }

    @Test
    void aSecondPlaceInTheSameCityEarnsOnlyThePlaceBonus_BR4_4() {
        TestUser user = createSignedInUser();
        createOk(user, placeIstanbul());

        GraphQlResponse response = createOkResponse(user, input(placeNorth()));

        assertThat(lines(response)).containsExactly(Map.entry("CHECKIN_BASE", 10), Map.entry("FIRST_VISIT_PLACE", 15));
        assertTotalsMatchTheLedger(user.id());
    }

    @Test
    void aNewCityInTheSameCountryEarnsCityButNotCountry_BR4_4() {
        TestUser user = createSignedInUser();
        createOk(user, placeIstanbul());
        clock.advance(Duration.ofHours(6));

        GraphQlResponse response = createOkResponse(user, input(placeAnkara()));

        assertThat(lines(response)).containsExactly(Map.entry("CHECKIN_BASE", 10), Map.entry("FIRST_VISIT_PLACE", 15),
                Map.entry("FIRST_VISIT_CITY", 50));
        assertTotalsMatchTheLedger(user.id());
    }

    @Test
    void aNewCountryEarnsTheCountryBonusAndAForeignCityKeyIsNormalized_BR4_4() {
        TestUser user = createSignedInUser();
        createOk(user, placeIstanbul());
        clock.advance(Duration.ofHours(24));

        GraphQlResponse response = createOkResponse(user, input(place("Mitte " + UUID.randomUUID(), BERLIN_LAT,
                BERLIN_LNG, "DE", "  Berlin ", null, null)));

        assertThat(lines(response)).containsEntry("FIRST_VISIT_CITY", 50).containsEntry("FIRST_VISIT_COUNTRY", 100);
        assertThat(jdbc.queryForList("SELECT source_id FROM point_transaction WHERE user_id = ? AND reason IN"
                + " ('FIRST_VISIT_CITY', 'FIRST_VISIT_COUNTRY') AND source_id NOT LIKE '%:34' AND source_id NOT LIKE '%:TR'"
                + " ORDER BY source_id", String.class, user.id())).containsExactlyInAnyOrder("1:DE", "1:de:berlin");
        assertTotalsMatchTheLedger(user.id());
    }

    @Test
    void aPlaceWithoutACityEarnsNoCityBonus_BR1_3() {
        TestUser user = createSignedInUser();
        UUID place = place("Nowhere " + UUID.randomUUID(), BERLIN_LAT, BERLIN_LNG, "DE", null, null, null);

        GraphQlResponse response = createOkResponse(user, input(place));

        assertThat(lines(response)).containsExactly(Map.entry("CHECKIN_BASE", 10), Map.entry("FIRST_VISIT_PLACE", 15),
                Map.entry("FIRST_VISIT_COUNTRY", 100));
    }

    @Test
    void aRepeatVisitEarnsOnlyTheBase_BR4_4() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        createOk(user, place);
        clock.advance(Duration.ofHours(13));

        GraphQlResponse response = createOkResponse(user, input(place));

        assertThat(lines(response)).containsExactly(Map.entry("CHECKIN_BASE", 10));
        assertTotalsMatchTheLedger(user.id());
    }

    // ---- nothing for non-eligible check-ins --------------------------------------------------------

    @Test
    void aCheckInInsideTheCooldownEarnsNothing_BR1_5_BR3_8() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        createOk(user, place);
        long before = total(user.id());
        clock.advance(Duration.ofHours(1));

        GraphQlResponse response = createOkResponse(user, withPhoto(user, input(place)));

        assertThat((Boolean) response.path("$.data.createCheckIn.scoringEligible")).isFalse();
        assertThat(total(response)).isZero();
        assertThat(lines(response)).isEmpty();
        assertThat(total(user.id())).isEqualTo(before);
        assertThat(ledgerRows(user.id())).hasSize(4);
        assertTotalsMatchTheLedger(user.id());
    }

    @Test
    void aMockedLocationEarnsNothingAndItsFirstVisitIsStillTheFirstVisit_BR1_5_BR4_4() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        Map<String, Object> mocked = input(place);
        double[] at = positionOf(place);
        mocked.put("position", position(at[0], at[1], 10.0, true));

        GraphQlResponse first = createOkResponse(user, mocked);
        clock.advance(Duration.ofHours(13));
        GraphQlResponse second = createOkResponse(user, input(place));

        assertThat((Boolean) first.path("$.data.createCheckIn.scoringEligible")).isFalse();
        assertThat(total(first)).isZero();
        // Literal BR-4.4: the place was visited before, so the later scoring check-in is not a first visit (D-060).
        assertThat(lines(second)).containsExactly(Map.entry("CHECKIN_BASE", 10));
        assertTotalsMatchTheLedger(user.id());
    }

    @Test
    void implausibleTravelEarnsNothing_BR1_5_BR3_9() {
        TestUser user = createSignedInUser();
        createOk(user, placeIstanbul());
        clock.advance(Duration.ofMinutes(5));

        GraphQlResponse response = createOkResponse(user, input(placeAnkara()));

        assertThat((String) response.path("$.data.createCheckIn.nonScoringReason")).isEqualTo("IMPLAUSIBLE_TRAVEL");
        assertThat(total(response)).isZero();
        assertThat(ledgerRows(user.id())).hasSize(4);
    }

    // ---- rules come from the table -----------------------------------------------------------------

    @Test
    void amountsAreReadFromThePointRuleTableAndAZeroAmountIsANoOp_BR4_1() {
        TestUser user = createSignedInUser();
        jdbc.update("UPDATE point_rule SET amount = 7 WHERE code = 'CHECKIN_BASE'");
        jdbc.update("UPDATE point_rule SET amount = 0 WHERE code = 'FIRST_VISIT_COUNTRY'");
        try {
            GraphQlResponse response = createOkResponse(user, input(placeIstanbul()));

            assertThat(lines(response)).containsExactly(Map.entry("CHECKIN_BASE", 7), Map.entry("FIRST_VISIT_PLACE", 15),
                    Map.entry("FIRST_VISIT_CITY", 50));
            assertThat(reasons(user.id(), false)).doesNotContain("FIRST_VISIT_COUNTRY");
            assertTotalsMatchTheLedger(user.id());
        } finally {
            jdbc.update("UPDATE point_rule SET amount = 10 WHERE code = 'CHECKIN_BASE'");
            jdbc.update("UPDATE point_rule SET amount = 100 WHERE code = 'FIRST_VISIT_COUNTRY'");
        }
    }

    @Test
    void theRulesAreSeededFromTheCatalog() {
        assertThat(jdbc.queryForList("SELECT code || '=' || amount FROM point_rule ORDER BY code", String.class))
                .containsExactly("BADGE_SPECIAL=100", "BADGE_STANDARD=50", "CHECKIN_BASE=10", "CHECKIN_WITH_PHOTO=5",
                        "FIRST_VISIT_CITY=50", "FIRST_VISIT_COUNTRY=100", "FIRST_VISIT_PLACE=15");
    }

    // ---- BR-5: result and replay, listener order, editing ---------------------------------------------------

    @Test
    void theResultAndItsReplayShowTheSameBreakdown_BR5_BR3_2() {
        TestUser user = createSignedInUser();
        Map<String, Object> input = input(placeIstanbul());

        GraphQlResponse first = createOkResponse(user, input);
        jdbc.update("UPDATE point_rule SET amount = 99 WHERE code = 'CHECKIN_BASE'");
        GraphQlResponse replay;
        try {
            replay = createOkResponse(user, input);
        } finally {
            jdbc.update("UPDATE point_rule SET amount = 10 WHERE code = 'CHECKIN_BASE'");
        }

        assertThat((Boolean) replay.path("$.data.createCheckIn.isReplay")).isTrue();
        assertThat(lines(replay)).isEqualTo(lines(first));
        assertThat(total(replay)).isEqualTo(175);
        assertThat(ledgerRows(user.id())).hasSize(4);
    }

    @Test
    void thePointsListenerRunsBeforeTheLaterListeners_D060() {
        TestUser user = createSignedInUser();
        List<String> seen = new ArrayList<>();
        events.whenCreated(event -> event.awards().pointLines().forEach(line -> seen.add(line.reason().name())));

        createOkResponse(user, input(placeIstanbul()));

        assertThat(seen).containsExactly("CHECKIN_BASE", "FIRST_VISIT_PLACE", "FIRST_VISIT_CITY", "FIRST_VISIT_COUNTRY");
    }

    @Test
    void editingNeverChangesThePoints_BR4_8() {
        TestUser user = createSignedInUser();
        GraphQlResponse created = createOkResponse(user, input(placeIstanbul()));
        UUID id = UUID.fromString(created.path("$.data.createCheckIn.checkIn.id"));
        List<Map<String, Object>> before = ledgerRows(user.id());

        Map<String, Object> edit = new java.util.HashMap<>();
        edit.put("checkInId", id.toString());
        edit.put("caption", "edited");
        edit.put("mediaIds", List.of(idOf(uploadJpeg(token(user))).toString()));
        ok(update(user, edit));

        assertThat(ledgerRows(user.id())).isEqualTo(before);
        assertThat(total(user.id())).isEqualTo(175);
    }

    // ---- BR-6.3, BR-6.4: reversal ---------------------------------------------------------------------

    @Test
    void deletingTheOnlyCheckInReversesEveryAward_BR6_3() {
        TestUser user = createSignedInUser();
        UUID id = createOk(user, withPhoto(user, input(placeIstanbul())));
        assertThat(total(user.id())).isEqualTo(180);
        clock.advance(Duration.ofHours(1));

        ok(delete(user, id));

        assertThat(total(user.id())).isZero();
        assertThat(reasons(user.id(), true)).hasSize(5);
        assertThat(jdbc.queryForList("""
                SELECT o.reason FROM point_transaction r JOIN point_transaction o ON o.id = r.reverses_id
                 WHERE r.user_id = ? ORDER BY o.reason""", String.class, user.id())).containsExactly("CHECKIN_BASE",
                "CHECKIN_WITH_PHOTO", "FIRST_VISIT_CITY", "FIRST_VISIT_COUNTRY", "FIRST_VISIT_PLACE");
        assertThat(jdbc.queryForObject("SELECT sum(amount) FROM point_transaction WHERE user_id = ? AND amount < 0",
                Integer.class, user.id())).isEqualTo(-180);
        assertThat(jdbc.queryForObject("SELECT points FROM user_monthly_points WHERE user_id = ?", Integer.class,
                user.id())).isZero();
        assertTotalsMatchTheLedger(user.id());
    }

    @Test
    void deletingTwiceReversesOnce_BR6_3() {
        TestUser user = createSignedInUser();
        UUID id = createOk(user, placeIstanbul());

        ok(delete(user, id));
        ok(delete(user, id));

        assertThat(reasons(user.id(), true)).hasSize(4);
        assertThat(total(user.id())).isZero();
    }

    @Test
    void aFirstVisitBonusStaysWhileAnotherCheckInRemainsAtThePlace_BR6_3() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        UUID first = createOk(user, place);
        clock.advance(Duration.ofHours(13));
        UUID second = createOk(user, place);
        assertThat(total(user.id())).isEqualTo(185);

        ok(delete(user, first));

        // Only the base of the deleted check-in goes; the place is still visited, so city, country and place stay.
        assertThat(reasons(user.id(), true)).containsExactly("REVERSAL");
        assertThat(total(user.id())).isEqualTo(175);
        ok(delete(user, second));
        assertThat(total(user.id())).isZero();
        assertTotalsMatchTheLedger(user.id());
    }

    @Test
    void cityAndCountryBonusesGoOnlyWhenNoCheckInRemainsThere_BR6_3() {
        TestUser user = createSignedInUser();
        UUID a = createOk(user, placeIstanbul());
        UUID b = createOk(user, placeNorth());
        assertThat(total(user.id())).isEqualTo(175 + 25);

        ok(delete(user, a));

        // The first place is no longer visited (15 + its base); the city and the country still hold the second one.
        assertThat(total(user.id())).isEqualTo(175 + 25 - 10 - 15);
        assertThat(reasons(user.id(), true)).hasSize(2);
        ok(delete(user, b));
        assertThat(total(user.id())).isZero();
        assertThat(reasons(user.id(), true)).hasSize(6);
        assertTotalsMatchTheLedger(user.id());
    }

    @Test
    void aReversedFirstVisitBonusCanBeEarnedAgainAndReversedAgain_BR6_3() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        UUID first = createOk(user, place);
        ok(delete(user, first));
        clock.advance(Duration.ofHours(13));

        GraphQlResponse again = createOkResponse(user, input(place));

        assertThat(lines(again)).containsEntry("FIRST_VISIT_PLACE", 15).containsEntry("FIRST_VISIT_CITY", 50)
                .containsEntry("FIRST_VISIT_COUNTRY", 100);
        assertThat(total(user.id())).isEqualTo(175);
        assertThat(jdbc.queryForList("SELECT source_id FROM point_transaction WHERE user_id = ? AND reason ="
                + " 'FIRST_VISIT_PLACE' ORDER BY source_id", String.class, user.id()))
                .containsExactly("1:" + place, "2:" + place);
        ok(delete(user, UUID.fromString(again.path("$.data.createCheckIn.checkIn.id"))));
        clock.advance(Duration.ofHours(13));
        GraphQlResponse third = createOkResponse(user, input(place));
        assertThat(lines(third)).containsEntry("FIRST_VISIT_PLACE", 15);
        assertThat(jdbc.queryForList("SELECT source_id FROM point_transaction WHERE user_id = ? AND reason ="
                + " 'FIRST_VISIT_CITY' ORDER BY source_id", String.class, user.id()))
                .containsExactly("1:34", "2:34", "3:34");
        assertThat(total(user.id())).isEqualTo(175);
        assertTotalsMatchTheLedger(user.id());
    }

    @Test
    void deletingANonScoringCheckInReversesNothingOfItsOwn_BR6_3() {
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        createOk(user, place);
        clock.advance(Duration.ofHours(1));
        UUID cooldown = createOk(user, place);

        ok(delete(user, cooldown));

        assertThat(reasons(user.id(), true)).isEmpty();
        assertThat(total(user.id())).isEqualTo(175);
    }

    @Test
    void aReversalReducesTheOpenMonthOfTheOriginalAward_BR6_4() {
        TestUser user = createSignedInUser();
        UUID id = createOk(user, placeIstanbul());
        clock.set(Instant.parse("2026-02-03T09:00:00Z"));

        ok(delete(user, id));

        assertThat(total(user.id())).isZero();
        assertThat(jdbc.queryForList("SELECT month || '/' || affects_month FROM point_transaction WHERE user_id = ?"
                + " AND reason = 'REVERSAL'", String.class, user.id())).containsOnly("2026-02/2026-01");
        assertThat(jdbc.queryForObject("SELECT points FROM user_monthly_points WHERE user_id = ? AND month = '2026-01'",
                Integer.class, user.id())).isZero();
        assertTotalsMatchTheLedger(user.id());
    }

    @Test
    void aReversalNeverChangesAFinalizedMonth_BR6_4_BR11() {
        TestUser user = createSignedInUser();
        UUID id = createOk(user, placeIstanbul());
        jdbc.update("INSERT INTO monthly_close (month, finalized_at) VALUES ('2026-01', now())");
        clock.set(Instant.parse("2026-02-03T09:00:00Z"));

        ok(delete(user, id));

        assertThat(total(user.id())).isZero();
        assertThat(jdbc.queryForObject("SELECT points FROM user_monthly_points WHERE user_id = ? AND month = '2026-01'",
                Integer.class, user.id())).isEqualTo(175);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM user_monthly_points WHERE user_id = ? AND month = '2026-02'",
                Integer.class, user.id())).isZero();
        assertThat(jdbc.queryForList("SELECT affects_month FROM point_transaction WHERE user_id = ? AND reason ="
                + " 'REVERSAL'", String.class, user.id())).containsOnlyNulls();
        assertTotalsMatchTheLedger(user.id());
    }

    @Test
    void aMonthIsTheCalendarMonthInTheAppTimezone_BR1_2() {
        TestUser user = createSignedInUser();
        clock.set(Instant.parse("2026-01-31T20:59:59Z"));
        UUID january = createOk(user, placeIstanbul());
        clock.set(Instant.parse("2026-01-31T21:00:00Z"));
        createOk(user, placeNorth());

        assertThat(jdbc.queryForObject("SELECT month FROM point_transaction WHERE user_id = ? AND source_id = ? AND"
                + " reason = 'CHECKIN_BASE'", String.class, user.id(), january.toString())).isEqualTo("2026-01");
        assertThat(jdbc.queryForList("SELECT month || '=' || points FROM user_monthly_points WHERE user_id = ? ORDER BY month",
                String.class, user.id())).containsExactly("2026-01=175", "2026-02=25");
        assertTotalsMatchTheLedger(user.id());
    }

    @Test
    void theTieBreakTimeIsTheTimeOfTheLastChange_BR4_7_BR10_4() {
        TestUser user = createSignedInUser();
        createOk(user, placeIstanbul());
        Instant first = jdbc.queryForObject("SELECT points_last_changed_at FROM user_stats WHERE user_id = ?",
                java.sql.Timestamp.class, user.id()).toInstant();
        clock.advance(Duration.ofMinutes(30));
        createOk(user, placeNorth());

        assertThat(first).isEqualTo(Instant.parse("2026-01-15T10:00:00Z"));
        assertThat(jdbc.queryForObject("SELECT points_last_changed_at FROM user_stats WHERE user_id = ?",
                java.sql.Timestamp.class, user.id()).toInstant()).isEqualTo(Instant.parse("2026-01-15T10:30:00Z"));
        assertThat(jdbc.queryForObject("SELECT last_changed_at FROM user_monthly_points WHERE user_id = ?",
                java.sql.Timestamp.class, user.id()).toInstant()).isEqualTo(Instant.parse("2026-01-15T10:30:00Z"));
    }


    // ---- BR-6.4: a close that commits while a reversal waits ---------------------------------------

    /** Polls until a backend waits for a lock on the monthly points rows: the reversal is queued behind the test. */
    private void waitUntilAReversalWaitsForTheMonthRow() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < deadline) {
            if (rows("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'"
                    + " AND query LIKE '%user_monthly_points%'") > 0) {
                return;
            }
            Thread.onSpinWait();
        }
        throw new AssertionError("the reversal never waited for the monthly row");
    }

    @Test
    void aCloseThatCommitsWhileAReversalWaitsForTheMonthRowLeavesTheMonthUnchanged_BR6_4_BR11() throws Exception {
        TestUser user = createSignedInUser();
        UUID id = createOk(user, placeIstanbul());
        clock.set(Instant.parse("2026-02-03T09:00:00Z"));
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try (java.sql.Connection close = jdbc.getDataSource().getConnection()) {
            close.setAutoCommit(false);
            // What the close does first (DATA_MODEL section 10): its marker, then the lock on the month's rows.
            try (java.sql.PreparedStatement marker = close.prepareStatement(
                    "INSERT INTO monthly_close (month, finalized_at) VALUES ('2026-01', now())");
                    java.sql.PreparedStatement lock = close.prepareStatement(
                            "SELECT 1 FROM user_monthly_points WHERE user_id = ? AND month = '2026-01' FOR UPDATE")) {
                marker.executeUpdate();
                lock.setObject(1, user.id());
                lock.executeQuery().close();
            }
            Future<GraphQlResponse> deletion = pool.submit(() -> delete(user, id));
            waitUntilAReversalWaitsForTheMonthRow();
            close.commit();

            ok(deletion.get(60, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }

        assertThat(total(user.id())).isZero();
        assertThat(jdbc.queryForObject("SELECT points FROM user_monthly_points WHERE user_id = ? AND month = '2026-01'",
                Integer.class, user.id())).isEqualTo(175);
        assertThat(jdbc.queryForList("SELECT affects_month FROM point_transaction WHERE user_id = ? AND reason ="
                + " 'REVERSAL'", String.class, user.id())).hasSize(4).containsOnlyNulls();
        assertTotalsMatchTheLedger(user.id());
    }

    @Test
    void aReversalThatRunsFirstIsSeenByTheCloseThatWaitsForTheMonthRow_BR6_4_BR11() throws Exception {
        TestUser user = createSignedInUser();
        UUID id = createOk(user, placeIstanbul());
        ok(delete(user, id));

        // The close locks the month's rows after its marker and reads the value that the reversal already wrote.
        assertThat(jdbc.queryForObject("SELECT points FROM user_monthly_points WHERE user_id = ? AND month = '2026-01'"
                + " FOR UPDATE", Integer.class, user.id())).isZero();
    }

    // ---- constraints of the ledger (BR-4.2, BR-4.3, BR-6.3) -----------------------------------------

    private void insertRaw(UUID userId, int amount, String reason, String sourceType, String sourceId, UUID reverses) {
        jdbc.update("INSERT INTO point_transaction (id, user_id, amount, reason, source_type, source_id, month,"
                + " reverses_id, created_at) VALUES (?, ?, ?, ?, ?, ?, '2026-01', ?, now())", UUID.randomUUID(), userId,
                amount, reason, sourceType, sourceId, reverses);
    }

    @Test
    void theDatabaseRefusesMalformedLedgerRows_BR4_2() {
        TestUser user = createSignedInUser();
        String badge = UUID.randomUUID().toString();
        insertRaw(user.id(), 50, "BADGE_STANDARD", "EARNED_BADGE", badge, null);
        UUID award = jdbc.queryForObject("SELECT id FROM point_transaction WHERE user_id = ?", UUID.class, user.id());

        // A zero amount is not a ledger row.
        assertThatThrownBy(() -> insertRaw(user.id(), 0, "BADGE_STANDARD", "EARNED_BADGE", "zero", null))
                .isInstanceOf(DataIntegrityViolationException.class);
        // ck_point_transaction_reversal: a reversal is negative, has the REVERSAL source type and names what it reverses ...
        assertThatThrownBy(() -> insertRaw(user.id(), 50, "REVERSAL", "REVERSAL", "a", award))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertRaw(user.id(), -50, "REVERSAL", "EARNED_BADGE", "b", award))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertRaw(user.id(), -50, "REVERSAL", "REVERSAL", "c", null))
                .isInstanceOf(DataIntegrityViolationException.class);
        // ... and nothing else does.
        assertThatThrownBy(() -> insertRaw(user.id(), -50, "BADGE_STANDARD", "EARNED_BADGE", "d", null))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertRaw(user.id(), 50, "BADGE_STANDARD", "EARNED_BADGE", "e", award))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(ledgerRows(user.id())).hasSize(1);
    }

    @Test
    void aTransactionCanBeReversedOnlyOnce_BR6_3() {
        TestUser user = createSignedInUser();
        insertRaw(user.id(), 50, "BADGE_STANDARD", "EARNED_BADGE", UUID.randomUUID().toString(), null);
        UUID award = jdbc.queryForObject("SELECT id FROM point_transaction WHERE user_id = ?", UUID.class, user.id());
        insertRaw(user.id(), -50, "REVERSAL", "REVERSAL", award.toString(), award);

        // The same reversal again (the key) and a second reversal under another source id (uq_point_transaction_reverses).
        assertThatThrownBy(() -> insertRaw(user.id(), -50, "REVERSAL", "REVERSAL", award.toString(), award))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertRaw(user.id(), -50, "REVERSAL", "REVERSAL", "another", award))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(ledgerRows(user.id())).hasSize(2);
    }

    @Test
    void thePairSourcesBelongToTheFirstVisitPathOnly_BR4_3() {
        TestUser user = createSignedInUser();
        for (PointSourceType pair : List.of(PointSourceType.PLACE, PointSourceType.CITY, PointSourceType.COUNTRY)) {
            assertThatThrownBy(() -> ledger.award(user.id(), PointReason.FIRST_VISIT_PLACE, pair, "1:x", 15))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(ledgerRows(user.id())).isEmpty();
    }

    // ---- the award API (P5-03, P5-04) --------------------------------------------------------------

    @Test
    void theAwardApiIsIdempotentPerSource_BR4_3_BR4_5() {
        TestUser user = createSignedInUser();
        String badge = UUID.randomUUID().toString();

        int first = ledger.award(user.id(), PointReason.BADGE_STANDARD, PointSourceType.EARNED_BADGE, badge,
                ledger.rules().amount(PointReason.BADGE_STANDARD));
        int repeat = ledger.award(user.id(), PointReason.BADGE_STANDARD, PointSourceType.EARNED_BADGE, badge, 50);
        int challenge = ledger.award(user.id(), PointReason.CHALLENGE_COMPLETED, PointSourceType.USER_CHALLENGE,
                UUID.randomUUID().toString(), 75);

        assertThat(first).isEqualTo(50);
        assertThat(repeat).isZero();
        assertThat(challenge).isEqualTo(75);
        assertThat(total(user.id())).isEqualTo(125);
        assertThat(ledgerRows(user.id())).hasSize(2);
        assertTotalsMatchTheLedger(user.id());
    }

    @Test
    void aZeroAmountOrAMissingAccountAwardsNothing_BR4_5() {
        TestUser user = createSignedInUser();

        assertThat(ledger.award(user.id(), PointReason.BADGE_SPECIAL, PointSourceType.EARNED_BADGE,
                UUID.randomUUID().toString(), 0)).isZero();
        assertThat(ledger.award(UUID.randomUUID(), PointReason.BADGE_SPECIAL, PointSourceType.EARNED_BADGE,
                UUID.randomUUID().toString(), 100)).isZero();

        assertThat(ledgerRows(user.id())).isEmpty();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM user_monthly_points WHERE user_id = ?", Integer.class,
                user.id())).isZero();
    }

    @Test
    void theAwardApiRefusesNegativeAmountsAndReversals_BR4_9() {
        TestUser user = createSignedInUser();
        String source = UUID.randomUUID().toString();

        assertThatThrownBy(() -> ledger.award(user.id(), PointReason.BADGE_STANDARD, PointSourceType.EARNED_BADGE,
                source, -5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ledger.award(user.id(), PointReason.REVERSAL, PointSourceType.REVERSAL, source, 5))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ledger.award(user.id(), PointReason.BADGE_STANDARD, PointSourceType.EARNED_BADGE, " ",
                5)).isInstanceOf(IllegalArgumentException.class);
        assertThat(ledgerRows(user.id())).isEmpty();
    }

    @Test
    void theDatabaseRefusesASecondRowForTheSameSource_BR4_3() {
        TestUser user = createSignedInUser();
        String source = UUID.randomUUID().toString();
        String insert = "INSERT INTO point_transaction (id, user_id, amount, reason, source_type, source_id, month, created_at)"
                + " VALUES (?, ?, 50, 'BADGE_STANDARD', 'EARNED_BADGE', ?, '2026-01', now())";
        jdbc.update(insert, UUID.randomUUID(), user.id(), source);

        assertThatThrownBy(() -> jdbc.update(insert, UUID.randomUUID(), user.id(), source))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void noMutationOrInputCanSetPoints_BR4_9() {
        Set<String> seen = new HashSet<>();
        List<String> offenders = new ArrayList<>();
        for (GraphQLFieldDefinition mutation : graphQlSource.schema().getMutationType().getFieldDefinitions()) {
            if (mutation.getName().toLowerCase().matches(".*(point|award|score|ledger).*")) {
                offenders.add("Mutation." + mutation.getName());
            }
            for (GraphQLArgument argument : mutation.getArguments()) {
                collectOffenders(GraphQLTypeUtil.unwrapAll(argument.getType()), seen, offenders);
            }
        }
        // ABU-8 is about users. The admin API (ADM-4, P6-01) is the one place that sets an amount, and an explicit allow-list names it:
        // a new admin field that sets points fails here until it is listed, and every admin root is refused to a non-administrator
        // before it runs (AdminAuthorizationIT enumerates them from the schema).
        List<String> allowed = List.of("Mutation.adminUpdatePointRule", "AdminCreateBadgeInput.rewardPoints",
                "AdminUpdateBadgeInput.rewardPoints", "AdminCreateChallengeTemplateInput.rewardPoints",
                "AdminUpdateChallengeTemplateInput.rewardPoints");
        assertThat(offenders).as("the admin allow-list is current").containsAll(allowed);
        offenders.removeAll(allowed);
        assertThat(offenders).as("mutation names or input fields that could set points").isEmpty();
    }

    private void collectOffenders(GraphQLType type, Set<String> seen, List<String> offenders) {
        if (!(type instanceof GraphQLInputObjectType input) || !seen.add(input.getName())) {
            return;
        }
        for (GraphQLInputObjectField field : input.getFieldDefinitions()) {
            if (field.getName().toLowerCase().matches(".*(point|award|score|ledger).*")) {
                offenders.add(input.getName() + "." + field.getName());
            }
            GraphQLType inner = GraphQLTypeUtil.unwrapAll(field.getType());
            if (inner instanceof GraphQLNamedType) {
                collectOffenders(inner, seen, offenders);
            }
        }
    }

    // ---- concurrency (BR-4.3, BR-22.4) ----------------------------------------------------------------

    private <T> List<T> concurrently(List<Callable<T>> actions) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(actions.size());
        try {
            CountDownLatch ready = new CountDownLatch(actions.size());
            CountDownLatch go = new CountDownLatch(1);
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> action : actions) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return action.call();
                }));
            }
            assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(120, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentDuplicateRequestsAwardOnce_BR4_3_BR22_4() throws Exception {
        TestUser user = createSignedInUser();
        Map<String, Object> input = input(placeIstanbul());
        List<Callable<GraphQlResponse>> calls = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            calls.add(() -> create(user, input));
        }

        List<GraphQlResponse> responses = concurrently(calls);

        for (GraphQlResponse response : responses) {
            assertThat(response.value("$.errors")).as(response.body()).isNull();
            assertThat(total(response)).isEqualTo(175);
        }
        assertThat(ledgerRows(user.id())).hasSize(4);
        assertThat(total(user.id())).isEqualTo(175);
        assertTotalsMatchTheLedger(user.id());
    }

    @Test
    void concurrentCheckInsOfOneUserGiveEachFirstVisitOnce_BR22_4() throws Exception {
        TestUser user = createSignedInUser();
        List<Callable<GraphQlResponse>> calls = new ArrayList<>();
        UUID sharedPlace = placeIstanbul();
        for (int i = 0; i < 8; i++) {
            // Four requests at one place and four at distinct places of the same city and country.
            UUID place = i < 4 ? sharedPlace : place("Spot " + i + UUID.randomUUID(), ISTANBUL_LAT + i * 0.01, ISTANBUL_LNG);
            calls.add(() -> create(user, input(place)));
        }

        List<GraphQlResponse> responses = concurrently(calls);

        for (GraphQlResponse response : responses) {
            assertThat(response.value("$.errors")).as(response.body()).isNull();
        }
        assertThat(rows("SELECT count(*) FROM point_transaction WHERE user_id = ? AND reason = 'FIRST_VISIT_CITY'",
                user.id())).isEqualTo(1);
        assertThat(rows("SELECT count(*) FROM point_transaction WHERE user_id = ? AND reason = 'FIRST_VISIT_COUNTRY'",
                user.id())).isEqualTo(1);
        // One bonus for the shared place and one for each of the four others.
        assertThat(rows("SELECT count(*) FROM point_transaction WHERE user_id = ? AND reason = 'FIRST_VISIT_PLACE'",
                user.id())).isEqualTo(5);
        assertThat(rows("SELECT count(*) FROM point_transaction WHERE user_id = ? AND reason = 'CHECKIN_BASE'",
                user.id())).isEqualTo(5);
        assertThat(responses.stream().mapToInt(this::total).sum()).isEqualTo((int) total(user.id()));
        assertTotalsMatchTheLedger(user.id());
    }

    @Test
    void concurrentAwardsFromJobsForOneSourceAwardOnce_BR4_3() throws Exception {
        TestUser user = createSignedInUser();
        String badge = UUID.randomUUID().toString();
        List<Callable<Integer>> calls = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            calls.add(() -> ledger.award(user.id(), PointReason.BADGE_STANDARD, PointSourceType.EARNED_BADGE, badge, 50));
        }

        List<Integer> results = concurrently(calls);

        assertThat(results.stream().mapToInt(Integer::intValue).sum()).isEqualTo(50);
        assertThat(total(user.id())).isEqualTo(50);
        assertTotalsMatchTheLedger(user.id());
    }

    @Test
    void concurrentDeletesOfOneCheckInReverseOnce_BR6_3() throws Exception {
        TestUser user = createSignedInUser();
        UUID id = createOk(user, placeIstanbul());
        List<Callable<GraphQlResponse>> calls = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            calls.add(() -> delete(user, id));
        }

        concurrently(calls).forEach(response -> assertThat(response.value("$.errors")).as(response.body()).isNull());

        assertThat(reasons(user.id(), true)).hasSize(4);
        assertThat(total(user.id())).isZero();
        assertTotalsMatchTheLedger(user.id());
    }


    @Test
    void creatingAndDeletingTheOnlyCheckInOfAPlaceAtTheSameTimeEndsConsistently_BR6_3_BR22_3() throws Exception {
        for (int round = 0; round < 4; round++) {
            TestUser user = createSignedInUser();
            UUID place = placeIstanbul();
            UUID first = createOk(user, place);
            assertThat(total(user.id())).isEqualTo(175);
            List<Callable<GraphQlResponse>> calls = List.of(() -> delete(user, first), () -> create(user, input(place)));

            concurrently(calls).forEach(response -> assertThat(response.value("$.errors")).as(response.body()).isNull());

            // Delete first: everything reversed and the new check-in (inside the cooldown) earns nothing: 0.
            // Create first: the place stays visited, only the base of the deleted one goes: 165.
            assertThat(total(user.id())).isIn(0L, 165L);
            assertTotalsMatchTheLedger(user.id());
        }
    }

    @Test
    void concurrentCreatesAndDeletesKeepTheTotalsEqualToTheLedger_BR22_3() throws Exception {
        TestUser user = createSignedInUser();
        List<UUID> existing = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            existing.add(createOk(user, place("Old " + i + UUID.randomUUID(), ISTANBUL_LAT + i * 0.01, ISTANBUL_LNG)));
        }
        List<Callable<GraphQlResponse>> calls = new ArrayList<>();
        for (UUID id : existing) {
            calls.add(() -> delete(user, id));
        }
        for (int i = 0; i < 4; i++) {
            UUID place = place("New " + i + UUID.randomUUID(), ISTANBUL_LAT + (i + 10) * 0.01, ISTANBUL_LNG);
            calls.add(() -> create(user, input(place)));
        }

        concurrently(calls).forEach(response -> assertThat(response.value("$.errors")).as(response.body()).isNull());

        assertTotalsMatchTheLedger(user.id());
        assertThat(total(user.id())).isGreaterThanOrEqualTo(0);
    }

    // ---- pointHistory (D-074) ---------------------------------------------------------------------------

    private static final String HISTORY = """
            query($first: Int, $after: String) { pointHistory(first: $first, after: $after) {
              edges { cursor node { id amount reason reversedReason createdAt month placeName badge { id } challengeTitle } }
              pageInfo { hasNextPage endCursor } totalPoints monthlyPoints } }""";

    private GraphQlResponse history(TestUser user, Integer first, String after) {
        Map<String, Object> variables = new java.util.HashMap<>();
        variables.put("first", first);
        variables.put("after", after);
        return graphql(HISTORY, variables, token(user));
    }

    @Test
    void theHistoryListsTheOwnLedgerNewestFirstWithLabelsAndTotals() {
        TestUser user = createSignedInUser();
        TestUser other = createSignedInUser();
        String name = "History Place " + UUID.randomUUID();
        UUID place = place(name, ISTANBUL_LAT, ISTANBUL_LNG);
        UUID id = createOk(user, place);
        createOk(other, placeNorth());
        clock.advance(Duration.ofHours(1));
        ok(delete(user, id));
        clock.advance(Duration.ofHours(1));

        GraphQlResponse response = ok(history(user, 50, null));

        List<String> reasons = response.path("$.data.pointHistory.edges[*].node.reason");
        assertThat(reasons).hasSize(8);
        assertThat(reasons.subList(0, 4)).containsOnly("REVERSAL");
        assertThat(reasons.subList(4, 8)).doesNotContain("REVERSAL");
        assertThat(response.<List<String>>path("$.data.pointHistory.edges[?(@.node.reason=='REVERSAL')].node.reversedReason"))
                .containsExactlyInAnyOrder("CHECKIN_BASE", "FIRST_VISIT_PLACE", "FIRST_VISIT_CITY", "FIRST_VISIT_COUNTRY");
        assertThat(response.<List<String>>path("$.data.pointHistory.edges[?(@.node.reason=='CHECKIN_BASE')].node.placeName"))
                .containsExactly(name);
        assertThat(response.<List<String>>path(
                "$.data.pointHistory.edges[?(@.node.reason=='REVERSAL' && @.node.reversedReason=='CHECKIN_BASE')].node.placeName"))
                .containsExactly(name);
        assertThat(response.<List<String>>path(
                "$.data.pointHistory.edges[?(@.node.reason=='FIRST_VISIT_PLACE')].node.placeName")).containsExactly(name);
        assertThat(response.<List<Object>>path(
                "$.data.pointHistory.edges[?(@.node.reason=='FIRST_VISIT_CITY')].node.placeName")).containsOnlyNulls();
        assertThat(response.<List<Integer>>path("$.data.pointHistory.edges[?(@.node.reason=='REVERSAL')].node.amount"))
                .allMatch(amount -> amount < 0);
        assertThat(response.<List<String>>path("$.data.pointHistory.edges[*].node.month")).containsOnly("2026-01");
        assertThat((Integer) response.path("$.data.pointHistory.totalPoints")).isZero();
        assertThat((Integer) response.path("$.data.pointHistory.monthlyPoints")).isZero();
        assertThat(response.<List<Object>>path("$.data.pointHistory.edges[*].node.badge")).containsOnlyNulls();
        assertThat(response.<List<Object>>path("$.data.pointHistory.edges[*].node.challengeTitle")).containsOnlyNulls();
        assertThat((Boolean) response.path("$.data.pointHistory.pageInfo.hasNextPage")).isFalse();
    }

    @Test
    void theHistoryTotalsAreTheLedgerSumAndTheCurrentMonth() {
        TestUser user = createSignedInUser();
        createOk(user, placeIstanbul());
        clock.set(Instant.parse("2026-02-10T09:00:00Z"));
        createOk(user, placeNorth());

        GraphQlResponse response = ok(history(user, null, null));

        assertThat((Integer) response.path("$.data.pointHistory.totalPoints")).isEqualTo(200);
        assertThat((Integer) response.path("$.data.pointHistory.monthlyPoints")).isEqualTo(25);
    }

    @Test
    void pagesCoverTheLedgerOnceWithoutGapsOrRepeats() {
        TestUser user = createSignedInUser();
        createOk(user, placeIstanbul());
        clock.advance(Duration.ofHours(1));
        createOk(user, placeNorth());
        clock.advance(Duration.ofHours(1));
        createOk(user, placeAnkara());
        List<String> all = new ArrayList<>();
        String after = null;
        int pages = 0;
        do {
            GraphQlResponse page = ok(history(user, 4, after));
            List<String> ids = page.path("$.data.pointHistory.edges[*].node.id");
            assertThat(ids).hasSizeLessThanOrEqualTo(4);
            all.addAll(ids);
            after = (Boolean) page.path("$.data.pointHistory.pageInfo.hasNextPage")
                    ? page.path("$.data.pointHistory.pageInfo.endCursor") : null;
            pages++;
        } while (after != null && pages < 10);

        assertThat(all).hasSize(9).doesNotHaveDuplicates();
        assertThat(all).containsExactlyInAnyOrderElementsOf(jdbc.queryForList(
                "SELECT id::text FROM point_transaction WHERE user_id = ?", String.class, user.id()));
        List<String> ordered = jdbc.queryForList(
                "SELECT id::text FROM point_transaction WHERE user_id = ? ORDER BY created_at DESC, id DESC", String.class,
                user.id());
        assertThat(all).isEqualTo(ordered);
    }

    @Test
    void theHistoryRejectsBadPagingAndNeverShowsAnotherUsersRows() {
        TestUser user = createSignedInUser();
        TestUser other = createSignedInUser();
        createOk(other, placeIstanbul());

        assertThat(history(user, 0, null).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(history(user, 51, null).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(history(user, 10, "not-a-cursor").errorCode()).isEqualTo("VALIDATION_FAILED");
        GraphQlResponse mine = ok(history(user, 10, null));
        assertThat(mine.<List<Object>>path("$.data.pointHistory.edges")).isEmpty();
        assertThat((Integer) mine.path("$.data.pointHistory.totalPoints")).isZero();
        assertThat(graphql(HISTORY, Map.of("first", 5), null).errorCode()).isEqualTo("UNAUTHENTICATED");
    }
}
