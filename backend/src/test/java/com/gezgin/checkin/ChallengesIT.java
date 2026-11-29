package com.gezgin.checkin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.settings.Settings;
import com.gezgin.gamification.ChallengeInstanceService;
import com.gezgin.support.GraphQlResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The challenge engine (P5-04): the seeded templates, the monthly instance generation (BR-9.1), every rule type of BR-9.3 with
 * scoring-eligible check-ins inside the window in the app time zone, completion exactly once with its reward (BR-9.4, BR-4.6),
 * expiry (BR-9.5), the listing sections (BR-9.6), progress bounds (BR-9.7) and the recount after a deletion (BR-6.6). The
 * clock is controlled; times are written in the app time zone (Europe/Istanbul, UTC+3, BR-1.1).
 */
class ChallengesIT extends CheckInTestBase {

    private static final Path CATALOG = Path.of("..", "docs", "product", "SEED_CATALOG.md");
    private static final ZoneId ISTANBUL = ZoneId.of("Europe/Istanbul");

    private static final String CHALLENGE = """
            id title current target status rewardPoints rewardBadge { code } endsAt description ruleType unit startsAt
            completedAt remainingSeconds periodMonth""";

    @Autowired
    ChallengeInstanceService generator;

    private int customOrder;

    @BeforeEach
    void relaxLimits() {
        settings.set(Settings.CHECKIN_MAX_PER_HOUR, 1000, null);
        settings.set(Settings.CHECKIN_MAX_PER_DAY, 1000, null);
        customOrder = 2000;
    }

    // ---- helpers ----------------------------------------------------------------------------------

    /** A local app-time-zone date and time, as an instant. */
    private static Instant local(String text) {
        return LocalDateTime.parse(text).atZone(ISTANBUL).toInstant();
    }

    private GraphQlResponse ok(GraphQlResponse response) {
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        return response;
    }

    /** Only the challenges of the test exist, so their effects can be told from those of the seeded catalog. */
    private void onlyTestChallenges() {
        jdbc.update("UPDATE challenge_template SET active = FALSE WHERE code NOT LIKE 'TEST\\_%'");
    }

    /** Only the badges of the test are active. */
    private void onlyTestBadges() {
        jdbc.update("UPDATE badge SET active = FALSE WHERE code NOT LIKE 'TEST\\_%'");
    }

    private UUID badge(String code, String rule, String params) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO badge (id, code, badge_group, tier, rule_type, rule_params, artwork_key, in_collection, sort_order,
                                   name_tr, name_en, description_tr, description_en)
                VALUES (?, ?, 'ACHIEVEMENT', 'STANDARD', ?, ?::jsonb, ?, TRUE, ?, ?, ?, 'd', 'd')""",
                id, code, rule, params, code.toLowerCase().replace('_', '-'), customOrder++, code, code);
        return id;
    }

    private UUID template(String code, String rule, int target, String params, int reward, UUID rewardBadge) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO challenge_template (id, code, rule_type, target, rule_params, reward_points, reward_badge_id,
                                                recurrence, name_tr, name_en)
                VALUES (?, ?, ?, ?, ?::jsonb, ?, ?, 'MONTHLY', ?, ?)""",
                id, "TEST_" + code, rule, target, params, reward, rewardBadge, "T-" + code, "E-" + code);
        return id;
    }

    private UUID template(String code, String rule, int target, String params, int reward) {
        return template(code, rule, target, params, reward, null);
    }

    /** Generates the instances of the month of the clock. */
    private int generate() {
        return generator.ensureInstances();
    }

    private UUID instance(String code, String period) {
        return jdbc.queryForObject("""
                SELECT c.id FROM challenge c JOIN challenge_template t ON t.id = c.template_id
                 WHERE t.code = ? AND c.period_key = ?""", UUID.class, "TEST_" + code, period);
    }

    /** The progress of the user in the instance, or null when the user has no row yet (BR-9.2). */
    private Integer progress(TestUser user, String code, String period) {
        List<Integer> rows = jdbc.queryForList("SELECT progress FROM user_challenge WHERE user_id = ? AND challenge_id = ?",
                Integer.class, user.id(), instance(code, period));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private String status(TestUser user, String code, String period) {
        List<String> rows = jdbc.queryForList("SELECT status FROM user_challenge WHERE user_id = ? AND challenge_id = ?",
                String.class, user.id(), instance(code, period));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private static final String RESULT = """
            mutation($input: CreateCheckInInput!) { createCheckIn(input: $input) {
              checkIn { id } isReplay scoringEligible nonScoringReason points { lines { reason amount } total }
              newBadges { code } completedChallenges { %s } challengeProgress { %s } } }""".formatted(CHALLENGE, CHALLENGE);

    private GraphQlResponse result(TestUser user, Map<String, Object> input) {
        return graphql(RESULT, Map.of("input", input), token(user));
    }

    /** A scoring check-in at a new place of Istanbul at the app-time-zone moment. */
    private GraphQlResponse at(TestUser user, String localTime) {
        clock.set(local(localTime));
        return ok(result(user, input(placeIstanbul())));
    }

    private GraphQlResponse inPlace(TestUser user, String localTime, UUID place) {
        clock.set(local(localTime));
        return ok(result(user, input(place)));
    }

    private List<String> completedIds(GraphQlResponse response) {
        return response.path("$.data.createCheckIn.completedChallenges[*].id");
    }

    private int ledgerRows(TestUser user, String reason) {
        return rows("SELECT count(*) FROM point_transaction WHERE user_id = ? AND reason = ?", user.id(), reason);
    }

    private GraphQlResponse list(TestUser user, String section, Integer first, String after, String language) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("s", section);
        variables.put("first", first);
        variables.put("after", after);
        Map<String, String> headers = language == null ? Map.of() : Map.of("Accept-Language", language);
        return graphql("""
                query($s: ChallengeSection!, $first: Int, $after: String) {
                  challenges(section: $s, first: $first, after: $after) {
                    edges { cursor node { %s } } pageInfo { hasNextPage endCursor } } }""".formatted(CHALLENGE),
                variables, token(user), headers);
    }

    private List<String> titles(GraphQlResponse response) {
        return response.path("$.data.challenges.edges[*].node.title");
    }

    // ---- SEED_CATALOG section 5 -------------------------------------------------------------------

    @Test
    void theSeededTemplatesAreTheTwelveOfTheCatalogAsData_BR9_1() throws IOException {
        String text = Files.readString(CATALOG, StandardCharsets.UTF_8);
        String section = text.substring(text.indexOf("## 5. Challenge templates"), text.indexOf("## 6. Other seed values"));
        Matcher row = Pattern.compile("\\|\\s*`([A-Z_0-9]+)`\\s*\\|\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*\\|\\s*`([A-Z_]+)\\((.*?)\\)`"
                + "\\s*\\|\\s*(\\d+)\\s*\\|").matcher(section);
        int seen = 0;
        while (row.find()) {
            seen++;
            String code = row.group(1);
            Map<String, Object> db = jdbc.queryForMap("""
                    SELECT rule_type, target, rule_params::text AS params, reward_points, recurrence, active, name_tr, name_en,
                           reward_badge_id FROM challenge_template WHERE code = ?""", code);
            assertThat(db.get("name_tr")).as(code).isEqualTo(row.group(2));
            assertThat(db.get("name_en")).as(code).isEqualTo(row.group(3));
            assertThat(db.get("rule_type")).as(code).isEqualTo(row.group(4));
            assertThat(db.get("reward_points")).as(code).isEqualTo(Integer.parseInt(row.group(6)));
            assertThat(db.get("recurrence")).as(code).isEqualTo("MONTHLY");
            assertThat(db.get("active")).as(code).isEqualTo(true);
            assertThat(db.get("reward_badge_id")).as("no template has a reward badge initially").isNull();

            String args = row.group(5);
            switch (row.group(4)) {
                case "CHECKINS_IN_HOURS" -> {
                    String[] parts = args.split("\\s*,\\s*");
                    assertThat(db.get("target")).as(code).isEqualTo(Integer.parseInt(parts[0]));
                    assertThat(jdbc.queryForObject("SELECT (rule_params->>'fromHour')::int FROM challenge_template WHERE code = ?",
                            Integer.class, code)).as(code).isEqualTo(Integer.parseInt(parts[1]));
                    assertThat(jdbc.queryForObject("SELECT (rule_params->>'toHour')::int FROM challenge_template WHERE code = ?",
                            Integer.class, code)).as(code).isEqualTo(Integer.parseInt(parts[2]));
                }
                case "CATEGORY_DISTINCT_PLACES" -> {
                    String categories = args.substring(args.indexOf('[') + 1, args.indexOf(']'));
                    assertThat(db.get("target")).as(code).isEqualTo(Integer.parseInt(args.substring(args.indexOf(']') + 1)
                            .replace(",", "").strip()));
                    List<String> stored = jdbc.queryForList("""
                            SELECT jsonb_array_elements_text(rule_params->'categories') FROM challenge_template WHERE code = ?""",
                            String.class, code);
                    assertThat(stored).as(code).containsExactly(categories.split("\\s*,\\s*"));
                }
                default -> {
                    assertThat(db.get("target")).as(code).isEqualTo(Integer.parseInt(args.strip()));
                    assertThat((String) db.get("params")).as(code).isEqualTo("{}");
                }
            }
        }
        assertThat(seen).isEqualTo(12);
        assertThat(rows("SELECT count(*) FROM challenge_template")).isEqualTo(12);
    }

    // ---- BR-9.1 instances ---------------------------------------------------------------------------

    @Test
    void theJobCreatesOneInstancePerTemplateAndMonthAndRunningItAgainChangesNothing_BR9_1_BR22_5() {
        clock.set(Instant.parse("2026-01-15T10:00:00Z"));

        assertThat(generate()).isEqualTo(12);
        assertThat(generate()).as("the second run").isZero();
        assertThat(generator.ensureInstances(Instant.parse("2026-01-31T20:59:59Z"))).as("the last second of the month").isZero();

        assertThat(rows("SELECT count(*) FROM challenge")).isEqualTo(12);
        assertThat(rows("SELECT count(DISTINCT template_id) FROM challenge WHERE period_key = '2026-01'")).isEqualTo(12);
        // The window is the whole month of the app time zone: UTC+3 means the month starts at 21:00 UTC of the day before.
        Map<String, Object> night = jdbc.queryForMap("""
                SELECT c.starts_at, c.ends_at, c.title_tr, c.title_en, c.rule_type, c.target, c.reward_points
                  FROM challenge c JOIN challenge_template t ON t.id = c.template_id WHERE t.code = 'NIGHT_TRAVELER'""");
        assertThat(((java.sql.Timestamp) night.get("starts_at")).toInstant()).isEqualTo(Instant.parse("2025-12-31T21:00:00Z"));
        assertThat(((java.sql.Timestamp) night.get("ends_at")).toInstant()).isEqualTo(Instant.parse("2026-01-31T21:00:00Z"));
        assertThat(night.get("title_en")).isEqualTo("Night Traveler — January 2026");
        assertThat(night.get("title_tr")).isEqualTo("Gece Gezgini — Ocak 2026");
        assertThat(night.get("rule_type")).isEqualTo("CHECKINS_IN_HOURS");
        assertThat(night.get("target")).isEqualTo(3);
        assertThat(night.get("reward_points")).isEqualTo(100);
    }

    @Test
    void aNewMonthGetsItsInstancesAndAnEditedTemplateNeverChangesARunningOne_BR9_1() {
        onlyTestChallenges();
        template("EDIT", "TOTAL_CHECKINS", 2, "{}", 10);
        clock.set(local("2026-01-20T12:00:00"));
        assertThat(generate()).isEqualTo(1);

        jdbc.update("UPDATE challenge_template SET target = 5, reward_points = 999 WHERE code = 'TEST_EDIT'");
        assertThat(generate()).as("the same month again").isZero();
        clock.set(local("2026-02-01T00:00:00"));
        assertThat(generate()).isEqualTo(1);

        assertThat(jdbc.queryForObject("SELECT target FROM challenge WHERE id = ?", Integer.class, instance("EDIT", "2026-01")))
                .as("the running instance keeps its snapshot").isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT reward_points FROM challenge WHERE id = ?", Integer.class,
                instance("EDIT", "2026-01"))).isEqualTo(10);
        assertThat(jdbc.queryForObject("SELECT target FROM challenge WHERE id = ?", Integer.class, instance("EDIT", "2026-02")))
                .isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT reward_points FROM challenge WHERE id = ?", Integer.class,
                instance("EDIT", "2026-02"))).isEqualTo(999);
    }

    @Test
    void theJobCatchesUpTheMissedMonthsUpToTheCurrentOne_BR9_1() {
        onlyTestChallenges();
        template("CATCH", "TOTAL_CHECKINS", 2, "{}", 10);
        clock.set(local("2026-10-10T12:00:00"));
        assertThat(generate()).isEqualTo(1);

        // The application was down for two months and starts again in December.
        clock.set(local("2026-12-20T09:00:00"));
        assertThat(generate()).as("November and December").isEqualTo(2);

        List<String> periods = jdbc.queryForList("""
                SELECT c.period_key FROM challenge c JOIN challenge_template t ON t.id = c.template_id
                 WHERE t.code = 'TEST_CATCH' ORDER BY c.period_key""", String.class);
        assertThat(periods).containsExactly("2026-10", "2026-11", "2026-12");
        assertThat(generate()).isZero();
        // Months are the app time zone's: a December instant that is still November in UTC (no) or October in Istanbul.
        assertThat(jdbc.queryForObject("SELECT ends_at FROM challenge WHERE id = ?", java.time.OffsetDateTime.class,
                instance("CATCH", "2026-11")).toInstant()).isEqualTo(Instant.parse("2026-11-30T21:00:00Z"));
    }

    @Test
    void aTemplateThatIsInactiveOrDoesNotRecurGetsNoInstance_BR9_1() {
        onlyTestChallenges();
        template("OFF", "TOTAL_CHECKINS", 2, "{}", 10);
        template("ONCE", "TOTAL_CHECKINS", 2, "{}", 10);
        jdbc.update("UPDATE challenge_template SET active = FALSE WHERE code = 'TEST_OFF'");
        jdbc.update("UPDATE challenge_template SET recurrence = 'NONE' WHERE code = 'TEST_ONCE'");
        clock.set(local("2026-01-20T12:00:00"));

        assertThat(generate()).isZero();
        assertThat(rows("SELECT count(*) FROM challenge")).isZero();
    }

    @Test
    void twoRunsAtTheSameTimeCreateEachInstanceOnce_BR22_5() throws Exception {
        clock.set(local("2026-01-20T12:00:00"));
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            CountDownLatch go = new CountDownLatch(1);
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                futures.add(pool.submit(() -> {
                    go.await();
                    return generator.ensureInstances();
                }));
            }
            go.countDown();
            int created = 0;
            for (Future<Integer> future : futures) {
                created += future.get(60, TimeUnit.SECONDS);
            }
            assertThat(created).isEqualTo(12);
        } finally {
            pool.shutdownNow();
        }
        assertThat(rows("SELECT count(*) FROM challenge")).isEqualTo(12);
    }

    // ---- BR-9.3 rule types ---------------------------------------------------------------------------

    @Test
    void hourWindowsCountTheHoursOfTheAppTimeZoneAndOneMayWrapMidnight_BR9_3() {
        onlyTestChallenges();
        template("NIGHT", "CHECKINS_IN_HOURS", 100, "{\"fromHour\": 21, \"toHour\": 6}", 10);
        template("DAY", "CHECKINS_IN_HOURS", 100, "{\"fromHour\": 6, \"toHour\": 18}", 10);
        clock.set(local("2026-01-20T05:00:00"));
        generate();
        TestUser user = createSignedInUser();

        at(user, "2026-01-20T05:59:59"); // night only
        assertThat(progress(user, "NIGHT", "2026-01")).isEqualTo(1);
        assertThat(progress(user, "DAY", "2026-01")).isNull();
        at(user, "2026-01-20T06:00:00"); // the end of the night window is exclusive, the start of the day window inclusive
        assertThat(progress(user, "NIGHT", "2026-01")).isEqualTo(1);
        assertThat(progress(user, "DAY", "2026-01")).isEqualTo(1);
        at(user, "2026-01-20T17:59:59");
        assertThat(progress(user, "DAY", "2026-01")).isEqualTo(2);
        at(user, "2026-01-20T18:00:00"); // neither
        at(user, "2026-01-20T20:59:59"); // neither
        assertThat(progress(user, "NIGHT", "2026-01")).isEqualTo(1);
        assertThat(progress(user, "DAY", "2026-01")).isEqualTo(2);
        at(user, "2026-01-20T21:00:00");
        at(user, "2026-01-20T23:59:59");
        at(user, "2026-01-21T00:00:00"); // past midnight, still the wrapping night window

        assertThat(progress(user, "NIGHT", "2026-01")).isEqualTo(4);
        assertThat(progress(user, "DAY", "2026-01")).isEqualTo(2);
    }

    @Test
    void consecutiveDaysCountCalendarDaysOfTheAppTimeZoneAndSeveralCheckInsOnADayCountOnce_BR9_3_CHL5() {
        onlyTestChallenges();
        template("MARATHON", "CONSECUTIVE_DAYS", 3, "{}", 100);
        clock.set(local("2026-01-20T05:00:00"));
        generate();
        TestUser user = createSignedInUser();

        at(user, "2026-01-20T23:30:00");
        assertThat(progress(user, "MARATHON", "2026-01")).isEqualTo(1);
        // 00:30 on the 21st in Istanbul is still the 20th in UTC: the days are the app time zone's, so this is the second day.
        at(user, "2026-01-21T00:30:00");
        assertThat(progress(user, "MARATHON", "2026-01")).isEqualTo(2);
        // CHL-5: more check-ins on the same day do not add a day.
        at(user, "2026-01-21T12:00:00");
        at(user, "2026-01-21T18:00:00");
        at(user, "2026-01-21T19:00:00");
        assertThat(progress(user, "MARATHON", "2026-01")).isEqualTo(2);
        assertThat(status(user, "MARATHON", "2026-01")).isEqualTo("ACTIVE");
        // A gap does not lose the best run and starts a new one.
        at(user, "2026-01-23T10:00:00");
        assertThat(progress(user, "MARATHON", "2026-01")).isEqualTo(2);
        at(user, "2026-01-24T10:00:00");
        assertThat(progress(user, "MARATHON", "2026-01")).isEqualTo(2);
        GraphQlResponse done = at(user, "2026-01-25T10:00:00");

        assertThat(completedIds(done)).containsExactly(instance("MARATHON", "2026-01").toString());
        assertThat(status(user, "MARATHON", "2026-01")).isEqualTo("COMPLETED");
        assertThat(progress(user, "MARATHON", "2026-01")).isEqualTo(3);
    }

    @Test
    void threeCheckInsOnOneDayDoNotCompleteTheMarathon_CHL5() {
        onlyTestChallenges();
        template("MARATHON", "CONSECUTIVE_DAYS", 3, "{}", 100);
        clock.set(local("2026-01-20T05:00:00"));
        generate();
        TestUser user = createSignedInUser();

        at(user, "2026-01-20T09:00:00");
        at(user, "2026-01-20T10:00:00");
        GraphQlResponse third = at(user, "2026-01-20T11:00:00");

        assertThat(completedIds(third)).isEmpty();
        assertThat(progress(user, "MARATHON", "2026-01")).isEqualTo(1);
        assertThat(status(user, "MARATHON", "2026-01")).isEqualTo("ACTIVE");
        assertThat(ledgerRows(user, "CHALLENGE_COMPLETED")).isZero();
    }

    @Test
    void weekendCheckInsAreSaturdayAndSundayOfTheAppTimeZone_BR9_3() {
        onlyTestChallenges();
        template("WEEKEND", "WEEKEND_CHECKINS", 3, "{}", 75);
        clock.set(local("2026-01-16T12:00:00"));
        generate();
        TestUser user = createSignedInUser();

        at(user, "2026-01-16T23:30:00"); // Friday evening
        assertThat(progress(user, "WEEKEND", "2026-01")).isNull();
        at(user, "2026-01-17T00:30:00"); // Saturday 00:30 local is still Friday in UTC
        assertThat(progress(user, "WEEKEND", "2026-01")).isEqualTo(1);
        at(user, "2026-01-18T23:30:00"); // Sunday 23:30 local, already Monday in no zone but local
        assertThat(progress(user, "WEEKEND", "2026-01")).isEqualTo(2);
        at(user, "2026-01-19T00:30:00"); // Monday
        assertThat(progress(user, "WEEKEND", "2026-01")).isEqualTo(2);
        GraphQlResponse done = at(user, "2026-01-24T10:00:00");

        assertThat(completedIds(done)).hasSize(1);
    }

    @Test
    void photoCheckInsCountOnlyTheCheckInsThatHadAPhotoWhenCreated_BR9_3() {
        onlyTestChallenges();
        template("PHOTO", "PHOTO_CHECKINS", 2, "{}", 75);
        clock.set(local("2026-01-20T12:00:00"));
        generate();
        TestUser user = createSignedInUser();

        at(user, "2026-01-20T12:00:00");
        assertThat(progress(user, "PHOTO", "2026-01")).isNull();
        Map<String, Object> withPhoto = input(placeIstanbul());
        withPhoto.put("mediaIds", List.of(idOf(uploadJpeg(token(user))).toString()));
        ok(result(user, withPhoto));
        assertThat(progress(user, "PHOTO", "2026-01")).isEqualTo(1);
        at(user, "2026-01-20T12:05:00");
        assertThat(progress(user, "PHOTO", "2026-01")).isEqualTo(1);
        Map<String, Object> second = input(placeIstanbul());
        second.put("mediaIds", List.of(idOf(uploadJpeg(token(user))).toString()));
        GraphQlResponse done = ok(result(user, second));

        assertThat(completedIds(done)).hasSize(1);
    }

    @Test
    void categoryChallengesCountDistinctPlacesOfTheCategoriesOnly_BR9_3() {
        onlyTestChallenges();
        template("CATS", "CATEGORY_DISTINCT_PLACES", 2, "{\"categories\": [\"MUSEUM\", \"PARK\"]}", 100);
        clock.set(local("2026-01-20T12:00:00"));
        generate();
        TestUser user = createSignedInUser();
        UUID museum = placeIstanbul();
        UUID park = placeIstanbul();
        UUID restaurant = placeIstanbul();
        jdbc.update("UPDATE place SET category_code = 'MUSEUM' WHERE id = ?", museum);
        jdbc.update("UPDATE place SET category_code = 'PARK' WHERE id = ?", park);
        jdbc.update("UPDATE place SET category_code = 'RESTAURANT' WHERE id = ?", restaurant);

        inPlace(user, "2026-01-20T12:00:00", museum);
        assertThat(progress(user, "CATS", "2026-01")).isEqualTo(1);
        inPlace(user, "2026-01-20T12:30:00", restaurant);
        assertThat(progress(user, "CATS", "2026-01")).as("a place of another category").isEqualTo(1);
        inPlace(user, "2026-01-22T12:00:00", museum); // after the cooldown: scoring, but the same place
        assertThat(progress(user, "CATS", "2026-01")).as("the same place again").isEqualTo(1);
        GraphQlResponse done = inPlace(user, "2026-01-22T13:00:00", park);

        assertThat(completedIds(done)).hasSize(1);
        assertThat(progress(user, "CATS", "2026-01")).isEqualTo(2);
    }

    @Test
    void newCitiesAreCitiesWithNoCheckInEverBeforeTheWindowDeletedOnesIncluded_BR9_3() {
        onlyTestChallenges();
        template("CITIES", "NEW_CITIES", 2, "{}", 150);
        clock.set(local("2025-12-10T12:00:00"));
        TestUser user = createSignedInUser();
        TestUser other = createSignedInUser();
        // December: the user visited Istanbul; the other user visited Ankara and deleted that check-in.
        at(user, "2025-12-10T12:00:00");
        UUID gone = createOk(other, placeAnkara());
        ok(delete(other, gone));

        clock.set(local("2026-01-20T12:00:00"));
        generate();
        GraphQlResponse istanbul = at(user, "2026-01-20T12:00:00");
        assertThat(progress(user, "CITIES", "2026-01")).as("Istanbul is not new").isNull();
        assertThat(completedIds(istanbul)).isEmpty();
        clock.set(local("2026-01-21T12:00:00"));
        ok(result(user, input(placeAnkara())));
        assertThat(progress(user, "CITIES", "2026-01")).isEqualTo(1);
        clock.set(local("2026-01-21T13:00:00"));
        ok(result(user, input(placeAnkara())));
        assertThat(progress(user, "CITIES", "2026-01")).as("a second place of the same city").isEqualTo(1);
        clock.set(local("2026-01-23T12:00:00"));
        GraphQlResponse berlin = ok(result(user, input(placeBerlin())));
        assertThat(completedIds(berlin)).hasSize(1);

        // Deleting a check-in does not make its city new again.
        clock.set(local("2026-01-24T12:00:00"));
        ok(result(other, input(placeAnkara())));
        assertThat(progress(other, "CITIES", "2026-01")).as("the deleted December check-in still counts as a visit").isNull();
    }

    @Test
    void totalCheckInsStopAtTheEndOfTheMonthOfTheAppTimeZone_BR9_3() {
        onlyTestChallenges();
        template("TOTAL", "TOTAL_CHECKINS", 5, "{}", 200);
        clock.set(local("2026-01-31T23:00:00"));
        generate();
        TestUser user = createSignedInUser();

        // 23:59:59.999 local on the last day is January, the next instant is February (the end of a window is exclusive).
        clock.set(Instant.parse("2026-01-31T20:59:59.999Z"));
        ok(result(user, input(placeIstanbul())));
        assertThat(progress(user, "TOTAL", "2026-01")).isEqualTo(1);
        clock.set(Instant.parse("2026-01-31T21:00:00Z"));
        assertThat(generate()).isEqualTo(1);
        ok(result(user, input(placeIstanbul())));

        assertThat(progress(user, "TOTAL", "2026-01")).as("the February check-in is not January's").isEqualTo(1);
        assertThat(progress(user, "TOTAL", "2026-02")).isEqualTo(1);
    }

    @Test
    void badgeChallengesCountCollectionBadgesEarnedInsideTheWindowAndRewardBadgesChainInTheSameCheckIn_BR9_3_BR5() {
        onlyTestChallenges();
        onlyTestBadges();
        UUID reward = badge("TEST_REWARD", "DISTINCT_PLACES", "{\"n\": 1000}");
        template("FIRST", "TOTAL_CHECKINS", 1, "{}", 40, reward);
        template("BADGES", "BADGES_EARNED", 1, "{}", 10);
        clock.set(local("2026-01-20T12:00:00"));
        generate();
        TestUser user = createSignedInUser();

        GraphQlResponse response = at(user, "2026-01-20T12:00:00");

        // Step 6 grants the reward badge of FIRST, step 7 re-runs the badge rules, and BADGES then sees that badge: both complete.
        assertThat(completedIds(response)).containsExactlyInAnyOrder(instance("FIRST", "2026-01").toString(),
                instance("BADGES", "2026-01").toString());
        assertThat((List<String>) response.path("$.data.createCheckIn.newBadges[*].code")).containsExactly("TEST_REWARD");
        assertThat(ledgerRows(user, "CHALLENGE_COMPLETED")).isEqualTo(2);
        assertThat(ledgerRows(user, "BADGE_STANDARD")).isEqualTo(1);
    }

    @Test
    void badgesEarnedBeforeTheWindowDoNotCount_BR9_3() {
        onlyTestChallenges();
        onlyTestBadges();
        badge("TEST_FIRST", "FIRST_CHECKIN", "{}");
        template("BADGES", "BADGES_EARNED", 1, "{}", 10);
        clock.set(local("2025-12-20T12:00:00"));
        TestUser user = createSignedInUser();
        at(user, "2025-12-20T12:00:00"); // earns TEST_FIRST in December
        clock.set(local("2026-01-05T12:00:00"));
        generate();

        at(user, "2026-01-05T12:00:00");

        assertThat(progress(user, "BADGES", "2026-01")).isNull();
    }

    // ---- BR-1.5: non-scoring check-ins ------------------------------------------------------------------

    @Test
    void nonScoringCheckInsNeverAdvanceChallenges_BR1_5() {
        onlyTestChallenges();
        template("TOTAL", "TOTAL_CHECKINS", 3, "{}", 100);
        template("PHOTOS", "PHOTO_CHECKINS", 1, "{}", 100);
        clock.set(local("2026-01-20T12:00:00"));
        generate();
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();

        ok(result(user, input(place)));
        assertThat(progress(user, "TOTAL", "2026-01")).isEqualTo(1);

        // The same place within the cooldown: valid, not scoring.
        clock.set(local("2026-01-20T12:30:00"));
        Map<String, Object> repeat = input(place);
        repeat.put("mediaIds", List.of(idOf(uploadJpeg(token(user))).toString()));
        GraphQlResponse cooldown = ok(result(user, repeat));
        assertThat((String) cooldown.path("$.data.createCheckIn.nonScoringReason")).isEqualTo("SAME_PLACE_COOLDOWN");
        assertThat((List<?>) cooldown.path("$.data.createCheckIn.challengeProgress")).isEmpty();

        // A mocked position: flagged, not scoring.
        Map<String, Object> mocked = input(placeIstanbul());
        double[] position = positionOf(UUID.fromString(mocked.get("placeId").toString()));
        mocked.put("position", position(position[0], position[1], 10.0, true));
        mocked.put("mediaIds", List.of(idOf(uploadJpeg(token(user))).toString()));
        GraphQlResponse fake = ok(result(user, mocked));
        assertThat((String) fake.path("$.data.createCheckIn.nonScoringReason")).isEqualTo("MOCKED_LOCATION");

        // Implausible travel: Berlin minutes after Istanbul.
        clock.set(local("2026-01-20T12:45:00"));
        Map<String, Object> far = input(placeBerlin());
        far.put("mediaIds", List.of(idOf(uploadJpeg(token(user))).toString()));
        GraphQlResponse jump = ok(result(user, far));
        assertThat((String) jump.path("$.data.createCheckIn.nonScoringReason")).isEqualTo("IMPLAUSIBLE_TRAVEL");

        assertThat(progress(user, "TOTAL", "2026-01")).as("only the first check-in counted").isEqualTo(1);
        assertThat(progress(user, "PHOTOS", "2026-01")).as("no non-scoring photo check-in counted").isNull();
        assertThat(ledgerRows(user, "CHALLENGE_COMPLETED")).isZero();
    }

    // ---- BR-9.4 completion -----------------------------------------------------------------------------

    @Test
    void completionHappensOnceWithTheRewardPointsTheCounterAndTheNotification_BR9_4_BR4_6() {
        onlyTestChallenges();
        template("TWO", "TOTAL_CHECKINS", 2, "{}", 77);
        clock.set(local("2026-01-20T12:00:00"));
        generate();
        TestUser user = createSignedInUser();
        UUID challenge = instance("TWO", "2026-01");

        GraphQlResponse first = at(user, "2026-01-20T12:00:00");
        assertThat(completedIds(first)).isEmpty();
        assertThat((String) first.path("$.data.createCheckIn.challengeProgress[0].id")).isEqualTo(challenge.toString());
        assertThat((Integer) first.path("$.data.createCheckIn.challengeProgress[0].current")).isEqualTo(1);
        assertThat((Integer) first.path("$.data.createCheckIn.challengeProgress[0].target")).isEqualTo(2);
        assertThat((String) first.path("$.data.createCheckIn.challengeProgress[0].status")).isEqualTo("ACTIVE");

        clock.set(local("2026-01-20T13:00:00"));
        Map<String, Object> secondInput = input(placeIstanbul());
        GraphQlResponse second = ok(result(user, secondInput));
        assertThat(completedIds(second)).containsExactly(challenge.toString());
        assertThat((String) second.path("$.data.createCheckIn.completedChallenges[0].status")).isEqualTo("COMPLETED");
        assertThat((Integer) second.path("$.data.createCheckIn.completedChallenges[0].current")).isEqualTo(2);
        assertThat((Integer) second.path("$.data.createCheckIn.completedChallenges[0].rewardPoints")).isEqualTo(77);
        assertThat((String) second.path("$.data.createCheckIn.completedChallenges[0].completedAt")).isNotNull();
        assertThat((List<?>) second.path("$.data.createCheckIn.challengeProgress")).as("completed ones are not progress").isEmpty();
        List<String> reasons = second.path("$.data.createCheckIn.points.lines[*].reason");
        List<Integer> amounts = second.path("$.data.createCheckIn.points.lines[*].amount");
        assertThat(amounts.get(reasons.indexOf("CHALLENGE_COMPLETED"))).isEqualTo(77);

        // The ledger row is keyed by the user-challenge record, the counter and the notification follow.
        assertThat(jdbc.queryForObject("""
                SELECT amount FROM point_transaction WHERE user_id = ? AND reason = 'CHALLENGE_COMPLETED'
                   AND source_type = 'USER_CHALLENGE' AND source_id = ?""", Integer.class, user.id(), challenge.toString()))
                .isEqualTo(77);
        assertThat(jdbc.queryForObject("SELECT challenge_completed_count FROM user_stats WHERE user_id = ?", Integer.class,
                user.id())).isEqualTo(1);
        assertThat(rows("SELECT count(*) FROM notification WHERE recipient_id = ? AND type = 'CHALLENGE_COMPLETED'"
                + " AND challenge_id = ?", user.id(), challenge)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT total_points FROM user_stats WHERE user_id = ?", Long.class, user.id()))
                .isEqualTo(jdbc.queryForObject("SELECT sum(amount) FROM point_transaction WHERE user_id = ?", Long.class,
                        user.id()));

        // A third check-in changes nothing about the completed challenge.
        GraphQlResponse third = at(user, "2026-01-20T14:00:00");
        assertThat(completedIds(third)).isEmpty();
        assertThat((List<?>) third.path("$.data.createCheckIn.challengeProgress")).isEmpty();
        assertThat(ledgerRows(user, "CHALLENGE_COMPLETED")).isEqualTo(1);
        assertThat(rows("SELECT count(*) FROM notification WHERE recipient_id = ? AND type = 'CHALLENGE_COMPLETED'", user.id()))
                .isEqualTo(1);

        // The replay of the completing request reproduces the result (BR-3.2) and awards nothing again.
        GraphQlResponse replay = ok(result(user, secondInput));
        assertThat((Boolean) replay.path("$.data.createCheckIn.isReplay")).isTrue();
        assertThat(completedIds(replay)).containsExactly(challenge.toString());
        assertThat((Integer) replay.path("$.data.createCheckIn.points.total")).isEqualTo(
                (Integer) second.path("$.data.createCheckIn.points.total"));
        assertThat(ledgerRows(user, "CHALLENGE_COMPLETED")).isEqualTo(1);
    }

    @Test
    void concurrentCheckInsOfOneUserCompleteAChallengeOnce_BR9_4_BR22_2() throws Exception {
        onlyTestChallenges();
        template("RACE", "TOTAL_CHECKINS", 3, "{}", 90);
        clock.set(local("2026-01-20T12:00:00"));
        generate();
        TestUser user = createSignedInUser();
        int threads = 6;
        List<Map<String, Object>> inputs = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            inputs.add(input(placeIstanbul()));
        }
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
            List<String> completed = new ArrayList<>();
            for (Future<GraphQlResponse> future : futures) {
                GraphQlResponse response = future.get(60, TimeUnit.SECONDS);
                assertThat(response.value("$.errors")).as(response.body()).isNull();
                completed.addAll(completedIds(response));
            }
            assertThat(completed).as("exactly one response reports the completion").hasSize(1);
        } finally {
            pool.shutdownNow();
        }
        assertThat(ledgerRows(user, "CHALLENGE_COMPLETED")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT challenge_completed_count FROM user_stats WHERE user_id = ?", Integer.class,
                user.id())).isEqualTo(1);
        assertThat(rows("SELECT count(*) FROM notification WHERE recipient_id = ? AND type = 'CHALLENGE_COMPLETED'", user.id()))
                .isEqualTo(1);
        assertThat(status(user, "RACE", "2026-01")).isEqualTo("COMPLETED");
        assertThat(jdbc.queryForObject("SELECT total_points FROM user_stats WHERE user_id = ?", Long.class, user.id()))
                .isEqualTo(jdbc.queryForObject("SELECT sum(amount) FROM point_transaction WHERE user_id = ?", Long.class,
                        user.id()));
    }

    @Test
    void theRewardBadgeIsGrantedOnceWithItsPointsAndNotification_BR9_4() {
        onlyTestChallenges();
        onlyTestBadges();
        UUID reward = badge("TEST_REWARD", "DISTINCT_PLACES", "{\"n\": 1000}");
        template("BADGEREWARD", "TOTAL_CHECKINS", 2, "{}", 40, reward);
        clock.set(local("2026-01-20T12:00:00"));
        generate();
        TestUser user = createSignedInUser();

        at(user, "2026-01-20T12:00:00");
        GraphQlResponse done = at(user, "2026-01-20T13:00:00");

        assertThat((List<String>) done.path("$.data.createCheckIn.newBadges[*].code")).containsExactly("TEST_REWARD");
        assertThat((String) done.path("$.data.createCheckIn.completedChallenges[0].rewardBadge.code")).isEqualTo("TEST_REWARD");
        List<String> reasons = done.path("$.data.createCheckIn.points.lines[*].reason");
        List<Integer> amounts = done.path("$.data.createCheckIn.points.lines[*].amount");
        assertThat(amounts.get(reasons.indexOf("CHALLENGE_COMPLETED"))).isEqualTo(40);
        assertThat(amounts.get(reasons.indexOf("BADGE_STANDARD"))).isEqualTo(50);
        assertThat(rows("SELECT count(*) FROM earned_badge WHERE user_id = ? AND badge_id = ?", user.id(), reward)).isEqualTo(1);
        assertThat(rows("SELECT count(*) FROM notification WHERE recipient_id = ? AND type = 'BADGE_EARNED'", user.id()))
                .isEqualTo(1);
        assertThat(rows("SELECT count(*) FROM notification WHERE recipient_id = ? AND type = 'CHALLENGE_COMPLETED'", user.id()))
                .isEqualTo(1);

        at(user, "2026-01-20T14:00:00");
        assertThat(ledgerRows(user, "BADGE_STANDARD")).isEqualTo(1);
        assertThat(ledgerRows(user, "CHALLENGE_COMPLETED")).isEqualTo(1);
        assertThat(rows("SELECT count(*) FROM earned_badge WHERE user_id = ? AND badge_id = ?", user.id(), reward)).isEqualTo(1);
    }

    @Test
    void aRewardBadgeTheUserAlreadyHoldsIsNotGrantedAgainAndItsPointsAreNotRepeated_BR9_4_BR4_3() {
        onlyTestChallenges();
        onlyTestBadges();
        UUID reward = badge("TEST_REWARD", "FIRST_CHECKIN", "{}");
        template("HELD", "TOTAL_CHECKINS", 2, "{}", 40, reward);
        clock.set(local("2026-01-20T12:00:00"));
        generate();
        TestUser user = createSignedInUser();

        at(user, "2026-01-20T12:00:00"); // earns the badge by its own rule
        GraphQlResponse done = at(user, "2026-01-20T13:00:00");

        assertThat(completedIds(done)).hasSize(1);
        assertThat((List<?>) done.path("$.data.createCheckIn.newBadges")).isEmpty();
        assertThat(ledgerRows(user, "BADGE_STANDARD")).isEqualTo(1);
        assertThat(ledgerRows(user, "CHALLENGE_COMPLETED")).isEqualTo(1);
    }

    @Test
    void theTargetAndTheRewardComeFromTheTemplateRow_BR9_1() {
        onlyTestChallenges();
        template("SMALL", "TOTAL_CHECKINS", 1, "{}", 5);
        clock.set(local("2026-01-20T12:00:00"));
        generate();
        TestUser user = createSignedInUser();

        GraphQlResponse done = at(user, "2026-01-20T12:00:00");

        assertThat(completedIds(done)).hasSize(1);
        assertThat(ledgerRows(user, "CHALLENGE_COMPLETED")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT amount FROM point_transaction WHERE user_id = ? AND reason = 'CHALLENGE_COMPLETED'",
                Integer.class, user.id())).isEqualTo(5);
    }

    @Test
    void aZeroPointRewardCompletesWithoutALedgerRow_BR9_4() {
        onlyTestChallenges();
        template("NOPOINTS", "TOTAL_CHECKINS", 1, "{}", 0);
        clock.set(local("2026-01-20T12:00:00"));
        generate();
        TestUser user = createSignedInUser();

        GraphQlResponse done = at(user, "2026-01-20T12:00:00");

        assertThat(completedIds(done)).hasSize(1);
        assertThat(ledgerRows(user, "CHALLENGE_COMPLETED")).isZero();
        assertThat(status(user, "NOPOINTS", "2026-01")).isEqualTo("COMPLETED");
    }

    // ---- BR-9.5 expiry and BR-9.6 listing ---------------------------------------------------------------

    @Test
    void anUncompletedChallengeExpiresAtTheEndOfItsWindowWithoutRewardAndMovesToPast_BR9_5() {
        onlyTestChallenges();
        template("EXP", "TOTAL_CHECKINS", 3, "{}", 100);
        clock.set(local("2026-01-20T12:00:00"));
        generate();
        TestUser user = createSignedInUser();
        at(user, "2026-01-20T12:00:00");
        at(user, "2026-01-21T12:00:00");

        // Just before the end it is still active, with the time left computed by the server.
        clock.set(Instant.parse("2026-01-31T20:58:30Z"));
        GraphQlResponse active = ok(list(user, "ACTIVE", null, null, "en"));
        assertThat((String) active.path("$.data.challenges.edges[0].node.status")).isEqualTo("ACTIVE");
        assertThat((Integer) active.path("$.data.challenges.edges[0].node.remainingSeconds")).isEqualTo(90);
        assertThat((Integer) active.path("$.data.challenges.edges[0].node.current")).isEqualTo(2);

        // At the end: not active, not completed, in Past as EXPIRED with its progress; a late check-in changes nothing.
        clock.set(Instant.parse("2026-01-31T21:00:00Z"));
        assertThat((List<?>) ok(list(user, "ACTIVE", null, null, null)).path("$.data.challenges.edges")).isEmpty();
        assertThat((List<?>) ok(list(user, "COMPLETED", null, null, null)).path("$.data.challenges.edges")).isEmpty();
        GraphQlResponse past = ok(list(user, "PAST", null, null, null));
        assertThat((String) past.path("$.data.challenges.edges[0].node.status")).isEqualTo("EXPIRED");
        assertThat((Integer) past.path("$.data.challenges.edges[0].node.current")).isEqualTo(2);
        assertThat((Integer) past.path("$.data.challenges.edges[0].node.remainingSeconds")).isZero();

        generate();
        at(user, "2026-02-02T12:00:00");
        at(user, "2026-02-03T12:00:00");
        at(user, "2026-02-04T12:00:00");
        assertThat(progress(user, "EXP", "2026-01")).as("the January challenge stays where it ended").isEqualTo(2);
        assertThat(status(user, "EXP", "2026-01")).isEqualTo("ACTIVE");
        assertThat(progress(user, "EXP", "2026-02")).isEqualTo(3);
        assertThat(status(user, "EXP", "2026-02")).as("February's own challenge completed").isEqualTo("COMPLETED");
        assertThat(ledgerRows(user, "CHALLENGE_COMPLETED")).as("one reward, for February's instance").isEqualTo(1);
        GraphQlResponse later = ok(list(user, "PAST", null, null, null));
        assertThat((List<?>) later.path("$.data.challenges.edges")).hasSize(1);
        assertThat((String) later.path("$.data.challenges.edges[0].node.periodMonth")).isEqualTo("2026-01");
    }

    @Test
    void aCompletedChallengeStaysCompletedAfterItsPeriodAndNeverAppearsInPast_BR9_5_BR9_6() {
        onlyTestChallenges();
        template("DONE", "TOTAL_CHECKINS", 1, "{}", 100);
        clock.set(local("2026-01-20T12:00:00"));
        generate();
        TestUser user = createSignedInUser();
        at(user, "2026-01-20T12:00:00");

        clock.set(local("2026-02-05T12:00:00"));
        generate();

        GraphQlResponse completed = ok(list(user, "COMPLETED", null, null, null));
        assertThat((String) completed.path("$.data.challenges.edges[0].node.status")).isEqualTo("COMPLETED");
        assertThat((String) completed.path("$.data.challenges.edges[0].node.periodMonth")).isEqualTo("2026-01");
        assertThat((Integer) completed.path("$.data.challenges.edges[0].node.remainingSeconds")).isZero();
        assertThat((List<?>) ok(list(user, "PAST", null, null, null)).path("$.data.challenges.edges")).isEmpty();
        GraphQlResponse active = ok(list(user, "ACTIVE", null, null, null));
        assertThat((List<String>) active.path("$.data.challenges.edges[*].node.periodMonth")).containsExactly("2026-02");
    }

    @Test
    void everyUserTakesPartInEveryActiveInstanceAndSeesOnlyTheirOwnProgress_BR9_2() {
        onlyTestChallenges();
        template("ALL", "TOTAL_CHECKINS", 3, "{}", 100);
        clock.set(local("2026-01-20T12:00:00"));
        generate();
        TestUser active = createSignedInUser();
        TestUser idle = createSignedInUser();
        at(active, "2026-01-20T12:00:00");

        GraphQlResponse idleList = ok(list(idle, "ACTIVE", null, null, null));
        GraphQlResponse activeList = ok(list(active, "ACTIVE", null, null, null));

        assertThat((Integer) idleList.path("$.data.challenges.edges[0].node.current")).as("no row yet means 0").isZero();
        assertThat((Integer) idleList.path("$.data.challenges.edges[0].node.target")).isEqualTo(3);
        assertThat((Integer) activeList.path("$.data.challenges.edges[0].node.current")).isEqualTo(1);
        assertThat(rows("SELECT count(*) FROM user_challenge WHERE user_id = ?", idle.id())).as("listing writes nothing").isZero();
    }

    @Test
    void sectionsAreOrderedAndPagedByTheContractAndTitlesFollowTheLanguage_BR9_6() {
        onlyTestChallenges();
        UUID a = template("A", "TOTAL_CHECKINS", 1, "{}", 10);
        UUID b = template("B", "TOTAL_CHECKINS", 100, "{}", 20);
        UUID c = template("C", "TOTAL_CHECKINS", 100, "{}", 30);
        clock.set(local("2026-01-10T12:00:00"));
        generate();
        // A one-off instance of template B that ends earlier than the monthly ones.
        UUID early = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO challenge (id, template_id, period_key, title_tr, title_en, rule_type, target, rule_params, reward_points,
                                       starts_at, ends_at)
                VALUES (?, ?, NULL, 'Erken', 'Early', 'TOTAL_CHECKINS', 100, '{}'::jsonb, 5, ?, ?)""",
                early, b, java.sql.Timestamp.from(local("2026-01-01T00:00:00")), java.sql.Timestamp.from(local("2026-01-20T00:00:00")));
        TestUser user = createSignedInUser();

        GraphQlResponse all = ok(list(user, "ACTIVE", null, null, "en"));
        List<String> ids = all.path("$.data.challenges.edges[*].node.id");
        UUID monthlyB = instance("B", "2026-01");
        UUID monthlyC = instance("C", "2026-01");
        UUID monthlyA = instance("A", "2026-01");
        List<UUID> sameEnd = new ArrayList<>(List.of(monthlyA, monthlyB, monthlyC));
        sameEnd.sort((x, y) -> y.toString().compareTo(x.toString()));
        // Soonest end first; ties by id descending (the order of PostgreSQL's uuid comparison equals the text order of the
        // canonical lower-case form).
        assertThat(ids).hasSize(4);
        assertThat(ids.get(0)).isEqualTo(early.toString());
        assertThat(ids.subList(1, 4)).containsExactlyInAnyOrderElementsOf(sameEnd.stream().map(UUID::toString).toList());
        assertThat(ids.subList(1, 4)).isSortedAccordingTo((x, y) -> y.compareTo(x));
        assertThat((String) all.path("$.data.challenges.edges[0].node.title")).isEqualTo("Early");
        List<String> months = all.path("$.data.challenges.edges[*].node.periodMonth");
        assertThat(months.stream().filter(java.util.Objects::nonNull).toList()).containsOnly("2026-01");

        // Paging by cursor visits every item once.
        List<String> paged = new ArrayList<>();
        String after = null;
        for (int i = 0; i < 4; i++) {
            GraphQlResponse page = ok(list(user, "ACTIVE", 1, after, null));
            paged.addAll(page.path("$.data.challenges.edges[*].node.id"));
            after = page.path("$.data.challenges.pageInfo.endCursor");
            assertThat((Boolean) page.path("$.data.challenges.pageInfo.hasNextPage")).isEqualTo(i < 3);
        }
        assertThat(paged).isEqualTo(ids);

        // Completed: most recent completion first.
        at(user, "2026-01-10T12:00:00"); // completes A (target 1)
        jdbc.update("UPDATE challenge SET target = 1 WHERE id = ?", monthlyB);
        at(user, "2026-01-10T13:00:00"); // completes B (target 1 now)
        GraphQlResponse completed = ok(list(user, "COMPLETED", null, null, "en"));
        assertThat((List<String>) completed.path("$.data.challenges.edges[*].node.title"))
                .containsExactly("E-B — January 2026", "E-A — January 2026");
        GraphQlResponse tr = ok(list(user, "COMPLETED", 1, null, "tr"));
        assertThat((String) tr.path("$.data.challenges.edges[0].node.title")).isEqualTo("T-B — Ocak 2026");
        assertThat((String) tr.path("$.data.challenges.edges[0].node.description")).isEqualTo("1 check-in yap.");
        GraphQlResponse second = ok(list(user, "COMPLETED", 1, tr.path("$.data.challenges.pageInfo.endCursor"), "en"));
        assertThat((String) second.path("$.data.challenges.edges[0].node.id")).isEqualTo(monthlyA.toString());
        assertThat((Boolean) second.path("$.data.challenges.pageInfo.hasNextPage")).isFalse();
        assertThat(a).isNotNull();
        assertThat(c).isNotNull();
    }

    @Test
    void theListingDescribesTheRuleInTheRequestLanguageWithItsUnitAndRewardBadge_CHL1_CHL9() {
        onlyTestChallenges();
        onlyTestBadges();
        UUID reward = badge("TEST_REWARD", "DISTINCT_PLACES", "{\"n\": 1000}");
        template("NIGHT", "CHECKINS_IN_HOURS", 3, "{\"fromHour\": 21, \"toHour\": 6}", 100, reward);
        template("CITY", "NEW_CITIES", 2, "{}", 10);
        template("DAYS", "CONSECUTIVE_DAYS", 3, "{}", 10);
        template("CATS", "CATEGORY_DISTINCT_PLACES", 3, "{\"categories\": [\"MUSEUM\"]}", 10);
        clock.set(local("2026-01-10T12:00:00"));
        generate();
        TestUser user = createSignedInUser();

        GraphQlResponse en = ok(list(user, "ACTIVE", 50, null, "en"));
        GraphQlResponse tr = ok(list(user, "ACTIVE", 50, null, "tr"));

        Map<String, Map<String, Object>> byTitle = new HashMap<>();
        List<Map<String, Object>> nodes = en.path("$.data.challenges.edges[*].node");
        nodes.forEach(node -> byTitle.put((String) node.get("title"), node));
        Map<String, Object> night = byTitle.get("E-NIGHT — January 2026");
        assertThat(night.get("description")).isEqualTo("Check in 3 times between 21:00 and 06:00.");
        assertThat(night.get("ruleType")).isEqualTo("CHECKINS_IN_HOURS");
        assertThat(night.get("unit")).isEqualTo("CHECKINS");
        assertThat(((Map<?, ?>) night.get("rewardBadge")).get("code")).isEqualTo("TEST_REWARD");
        assertThat(night.get("rewardPoints")).isEqualTo(100);
        assertThat(night.get("startsAt")).isEqualTo("2025-12-31T21:00:00.000Z");
        assertThat(night.get("endsAt")).isEqualTo("2026-01-31T21:00:00.000Z");
        assertThat(night.get("completedAt")).isNull();
        assertThat(byTitle.get("E-CITY — January 2026").get("unit")).isEqualTo("CITIES");
        assertThat(byTitle.get("E-DAYS — January 2026").get("unit")).isEqualTo("DAYS");
        assertThat(byTitle.get("E-DAYS — January 2026").get("description")).isEqualTo("Check in on 3 consecutive days.");
        assertThat(byTitle.get("E-CATS — January 2026").get("unit")).isEqualTo("PLACES");
        assertThat((String) byTitle.get("E-CATS — January 2026").get("description")).startsWith("Check in at 3 different places");
        List<String> trDescriptions = tr.path("$.data.challenges.edges[*].node.description");
        assertThat(trDescriptions).contains("21:00 ile 06:00 arasında 3 kez check-in yap.", "Üst üste 3 gün check-in yap.");
    }

    @Test
    void theListRejectsBadPageSizesAndCursorsAndAnonymousCallers_BR9_6() {
        TestUser user = createSignedInUser();

        assertThat(list(user, "ACTIVE", 0, null, null).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(list(user, "ACTIVE", 51, null, null).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(list(user, "ACTIVE", 10, "not-a-cursor", null).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(graphql("{ challenges(section: ACTIVE) { pageInfo { hasNextPage } } }").errorCode())
                .isEqualTo("UNAUTHENTICATED");
        ok(list(user, "ACTIVE", 50, null, null));
    }

    @Test
    void aUserDoesNotSeeInstancesThatEndedBeforeTheAccountExisted_BR9_2() {
        onlyTestChallenges();
        template("OLD", "TOTAL_CHECKINS", 3, "{}", 100);
        clock.set(local("2025-10-10T12:00:00"));
        generate();
        clock.set(local("2026-01-10T12:00:00"));
        generate(); // November, December and January
        TestUser user = createSignedInUser();

        clock.set(local("2026-02-05T12:00:00"));
        generate();

        GraphQlResponse past = ok(list(user, "PAST", 50, null, null));
        assertThat((List<String>) past.path("$.data.challenges.edges[*].node.periodMonth")).containsExactly("2026-01");
    }

    @Test
    void progressStaysWithinZeroAndTheTargetEvenWhenMoreCheckInsCountAndTheDatabaseRefusesOtherValues_BR9_7() {
        onlyTestChallenges();
        template("BOUND", "TOTAL_CHECKINS", 2, "{}", 10);
        clock.set(local("2026-01-20T12:00:00"));
        generate();
        TestUser user = createSignedInUser();
        // More check-ins than the target: the stored and listed progress stops at the target.
        at(user, "2026-01-20T12:00:00");
        at(user, "2026-01-20T13:00:00");
        at(user, "2026-01-20T14:00:00");
        at(user, "2026-01-20T15:00:00");

        assertThat(progress(user, "BOUND", "2026-01")).isEqualTo(2);
        GraphQlResponse completed = ok(list(user, "COMPLETED", null, null, null));
        assertThat((Integer) completed.path("$.data.challenges.edges[0].node.current")).isEqualTo(2);
        UUID challenge = instance("BOUND", "2026-01");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(
                "UPDATE user_challenge SET progress = 3 WHERE user_id = ? AND challenge_id = ?", user.id(), challenge))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(
                "UPDATE user_challenge SET progress = -1, status = 'ACTIVE', completed_at = NULL WHERE user_id = ? AND challenge_id = ?",
                user.id(), challenge)).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    // ---- notification and history labels ---------------------------------------------------------------

    @Test
    void theCompletionNotificationAndThePointHistoryNameTheChallenge_BR15_1() {
        onlyTestChallenges();
        template("LABEL", "TOTAL_CHECKINS", 1, "{}", 25);
        clock.set(local("2026-01-20T12:00:00"));
        generate();
        TestUser user = createSignedInUser();
        at(user, "2026-01-20T12:00:00");

        GraphQlResponse notifications = ok(graphql("""
                { notifications(first: 10) { edges { node { type target challenge { %s } } } } }""".formatted(CHALLENGE),
                Map.of(), token(user)));
        assertThat((List<String>) notifications.path("$.data.notifications.edges[*].node.type")).contains("CHALLENGE_COMPLETED");
        List<Map<String, Object>> challenges = notifications.path(
                "$.data.notifications.edges[?(@.node.type == 'CHALLENGE_COMPLETED')].node.challenge");
        assertThat(challenges).hasSize(1);
        assertThat(challenges.get(0).get("status")).isEqualTo("COMPLETED");
        assertThat(challenges.get(0).get("title")).isEqualTo("T-LABEL — Ocak 2026");
        assertThat(challenges.get(0).get("id")).isEqualTo(instance("LABEL", "2026-01").toString());
        assertThat((List<String>) notifications.path(
                "$.data.notifications.edges[?(@.node.type == 'CHALLENGE_COMPLETED')].node.target")).containsExactly("CHALLENGE");

        GraphQlResponse history = ok(graphql("""
                { pointHistory(first: 20) { edges { node { reason amount challengeTitle } } } }""", Map.of(), token(user)));
        List<String> reasons = history.path("$.data.pointHistory.edges[*].node.reason");
        List<String> labels = history.path("$.data.pointHistory.edges[*].node.challengeTitle");
        assertThat(labels.get(reasons.indexOf("CHALLENGE_COMPLETED"))).isEqualTo("T-LABEL — Ocak 2026");
        assertThat(labels.stream().filter(java.util.Objects::nonNull)).hasSize(1);
    }

    // ---- BR-6.6 deletion --------------------------------------------------------------------------------

    @Test
    void deletingACheckInRecomputesActiveChallengesAndKeepsCompletedOnesWithTheirRewards_BR6_6() {
        onlyTestChallenges();
        template("SHORT", "TOTAL_CHECKINS", 3, "{}", 50);
        template("LONG", "TOTAL_CHECKINS", 100, "{}", 60);
        clock.set(local("2026-01-20T12:00:00"));
        generate();
        TestUser user = createSignedInUser();

        clock.set(local("2026-01-20T12:00:00"));
        UUID first = createOk(user, placeIstanbul());
        clock.set(local("2026-01-20T13:00:00"));
        createOk(user, placeIstanbul());
        clock.set(local("2026-01-20T14:00:00"));
        createOk(user, placeIstanbul());
        assertThat(status(user, "SHORT", "2026-01")).isEqualTo("COMPLETED");
        assertThat(progress(user, "LONG", "2026-01")).isEqualTo(3);
        int pointsBefore = jdbc.queryForObject("SELECT total_points FROM user_stats WHERE user_id = ?", Integer.class, user.id());

        clock.set(local("2026-01-21T09:00:00"));
        ok(delete(user, first));

        assertThat(progress(user, "LONG", "2026-01")).as("recomputed from the remaining check-ins").isEqualTo(2);
        assertThat(status(user, "SHORT", "2026-01")).as("a completed challenge stays").isEqualTo("COMPLETED");
        assertThat(progress(user, "SHORT", "2026-01")).isEqualTo(3);
        assertThat(ledgerRows(user, "CHALLENGE_COMPLETED")).as("its reward is not taken back").isEqualTo(1);
        assertThat(rows("SELECT count(*) FROM point_transaction WHERE user_id = ? AND reason = 'REVERSAL'", user.id()))
                .as("the points of the check-in itself are reversed").isPositive();
        assertThat(jdbc.queryForObject("SELECT total_points FROM user_stats WHERE user_id = ?", Integer.class, user.id()))
                .isLessThan(pointsBefore).isGreaterThan(pointsBefore - 60 - 50 - 1000);
        assertThat(jdbc.queryForObject("SELECT challenge_completed_count FROM user_stats WHERE user_id = ?", Integer.class,
                user.id())).isEqualTo(1);

        // Checking in again does not complete the finished challenge a second time.
        clock.set(local("2026-01-21T10:00:00"));
        ok(result(user, input(placeIstanbul())));
        assertThat(ledgerRows(user, "CHALLENGE_COMPLETED")).isEqualTo(1);
    }

    @Test
    void deletingACheckInShortensAConsecutiveRun_BR6_6() {
        onlyTestChallenges();
        template("MARATHON", "CONSECUTIVE_DAYS", 5, "{}", 100);
        clock.set(local("2026-01-20T12:00:00"));
        generate();
        TestUser user = createSignedInUser();

        clock.set(local("2026-01-20T12:00:00"));
        createOk(user, placeIstanbul());
        clock.set(local("2026-01-21T12:00:00"));
        UUID middle = createOk(user, placeIstanbul());
        clock.set(local("2026-01-22T12:00:00"));
        createOk(user, placeIstanbul());
        assertThat(progress(user, "MARATHON", "2026-01")).isEqualTo(3);

        ok(delete(user, middle));

        assertThat(progress(user, "MARATHON", "2026-01")).isEqualTo(1);
    }

    @Test
    void aDeletionNeverCompletesAChallengeItKeepsTheCountOneBelowTheTarget_BR6_6() {
        onlyTestChallenges();
        template("CAP", "TOTAL_CHECKINS", 4, "{}", 100);
        clock.set(local("2026-01-20T12:00:00"));
        generate();
        TestUser user = createSignedInUser();
        createOkAt(user, "2026-01-20T12:00:00");
        createOkAt(user, "2026-01-20T13:00:00");
        UUID last = createOkAt(user, "2026-01-20T14:00:00");
        assertThat(progress(user, "CAP", "2026-01")).isEqualTo(3);
        // The target is lowered behind the engine's back so that the recount after the deletion (2 check-ins) reaches it.
        UUID challenge = instance("CAP", "2026-01");
        jdbc.update("UPDATE challenge SET target = 2 WHERE id = ?", challenge);
        jdbc.update("UPDATE user_challenge SET target = 2, progress = 2 WHERE challenge_id = ?", challenge);
        int notifications = rows("SELECT count(*) FROM notification WHERE recipient_id = ?", user.id());
        int points = jdbc.queryForObject("SELECT total_points FROM user_stats WHERE user_id = ?", Integer.class, user.id());

        clock.set(local("2026-01-20T15:00:00"));
        ok(delete(user, last));

        assertThat(status(user, "CAP", "2026-01")).isEqualTo("ACTIVE");
        assertThat(progress(user, "CAP", "2026-01")).isEqualTo(1);
        assertThat(ledgerRows(user, "CHALLENGE_COMPLETED")).isZero();
        assertThat(rows("SELECT count(*) FROM notification WHERE recipient_id = ?", user.id())).isEqualTo(notifications);
        assertThat(jdbc.queryForObject("SELECT total_points FROM user_stats WHERE user_id = ?", Integer.class, user.id()))
                .isLessThan(points);
        assertThat(jdbc.queryForObject("SELECT challenge_completed_count FROM user_stats WHERE user_id = ?", Integer.class,
                user.id())).isZero();
    }

    private UUID createOkAt(TestUser user, String localTime) {
        clock.set(local(localTime));
        return createOk(user, placeIstanbul());
    }

    @Test
    void deletionRecountsHourWindowWeekendCategoryAndNewCityChallenges_BR6_6() {
        onlyTestChallenges();
        template("NIGHT", "CHECKINS_IN_HOURS", 100, "{\"fromHour\": 21, \"toHour\": 6}", 10);
        template("WEEKEND", "WEEKEND_CHECKINS", 100, "{}", 10);
        template("MUSEUMS", "CATEGORY_DISTINCT_PLACES", 100, "{\"categories\": [\"MUSEUM\"]}", 10);
        template("CITIES", "NEW_CITIES", 100, "{}", 10);
        clock.set(local("2026-01-16T12:00:00"));
        generate();
        TestUser user = createSignedInUser();
        UUID museumA = placeIstanbul();
        UUID museumB = placeIstanbul();
        jdbc.update("UPDATE place SET category_code = 'MUSEUM' WHERE id IN (?, ?)", museumA, museumB);

        // Saturday 22:00 (night, weekend, museum A, Istanbul) and Sunday 23:00 (night, weekend, museum B, Istanbul), then Ankara.
        clock.set(local("2026-01-17T22:00:00"));
        UUID first = createOk(user, museumA);
        clock.set(local("2026-01-18T23:00:00"));
        createOk(user, museumB);
        clock.set(local("2026-01-20T12:00:00"));
        UUID ankara = createOk(user, placeAnkara());
        assertThat(progress(user, "NIGHT", "2026-01")).isEqualTo(2);
        assertThat(progress(user, "WEEKEND", "2026-01")).isEqualTo(2);
        assertThat(progress(user, "MUSEUMS", "2026-01")).isEqualTo(2);
        assertThat(progress(user, "CITIES", "2026-01")).isEqualTo(2);

        clock.set(local("2026-01-21T12:00:00"));
        ok(delete(user, ankara));
        assertThat(progress(user, "CITIES", "2026-01")).as("Ankara is gone").isEqualTo(1);
        assertThat(progress(user, "NIGHT", "2026-01")).isEqualTo(2);

        ok(delete(user, first));
        assertThat(progress(user, "NIGHT", "2026-01")).isEqualTo(1);
        assertThat(progress(user, "WEEKEND", "2026-01")).isEqualTo(1);
        assertThat(progress(user, "MUSEUMS", "2026-01")).isEqualTo(1);
        assertThat(progress(user, "CITIES", "2026-01")).as("Istanbul is still visited through the other check-in").isEqualTo(1);
    }

    @Test
    void deletingANonScoringCheckInChangesNoProgress_BR6_6() {
        onlyTestChallenges();
        template("TOTAL", "TOTAL_CHECKINS", 5, "{}", 100);
        clock.set(local("2026-01-20T12:00:00"));
        generate();
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        clock.set(local("2026-01-20T12:00:00"));
        createOk(user, place);
        clock.set(local("2026-01-20T12:30:00"));
        UUID cooldown = createOk(user, place);

        ok(delete(user, cooldown));

        assertThat(progress(user, "TOTAL", "2026-01")).isEqualTo(1);
    }

    // ---- after the check-in: what a viewer sees as the progress of a result --------------------------------

    @Test
    void theResultListsTheChangedProgressAsItWasAtTheTimeAndAReplayShowsTheSame_BR3_2() {
        onlyTestChallenges();
        template("SEE", "TOTAL_CHECKINS", 3, "{}", 10);
        clock.set(local("2026-01-20T12:00:00"));
        generate();
        TestUser user = createSignedInUser();

        clock.set(local("2026-01-20T12:00:00"));
        Map<String, Object> firstInput = input(placeIstanbul());
        GraphQlResponse first = ok(result(user, firstInput));
        at(user, "2026-01-20T13:00:00");

        GraphQlResponse replay = ok(result(user, firstInput));
        assertThat((Boolean) replay.path("$.data.createCheckIn.isReplay")).isTrue();
        assertThat((Integer) replay.path("$.data.createCheckIn.challengeProgress[0].current")).isEqualTo(1);
        assertThat((String) replay.path("$.data.createCheckIn.challengeProgress[0].status")).isEqualTo("ACTIVE");
        assertThat((Integer) first.path("$.data.createCheckIn.challengeProgress[0].current")).isEqualTo(1);
        assertThat((Integer) first.path("$.data.createCheckIn.challengeProgress[0].remainingSeconds")).isPositive();
    }
}
