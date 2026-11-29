package com.gezgin.gamification;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.IntegrationTestBase;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * The statistics statements on a generated data set (P5-06, DATA_MODEL section 10 "Statistics (P5-06)"): 3 000 other users with 60
 * check-ins each (180 000 rows) and one user with 3 000 check-ins at 300 places. The plans are read with {@code EXPLAIN (ANALYZE, BUFFERS)}
 * after {@code ANALYZE}; every statement must be driven by the key of the user (a table of other users is never scanned sequentially) and
 * the plans are printed for the document. The assertions accept the equivalent indexes that start with the user, so a different planner
 * choice between them does not fail the test. The data is removed by the next test's cleanup.
 */
class StatisticsIndexIT extends IntegrationTestBase {

    private static final int USERS = 3_000;

    private NamedParameterJdbcTemplate named() {
        return new NamedParameterJdbcTemplate(jdbc.getDataSource());
    }

    private String plan(String title, String sql, Map<String, Object> params) {
        String plan = String.join("\n",
                named().queryForList("EXPLAIN (ANALYZE, BUFFERS, COSTS OFF, TIMING OFF) " + sql, params, String.class));
        System.out.println("=== PLAN " + title + "\n" + plan);
        return plan;
    }

    private static String citySql() throws ReflectiveOperationException {
        Field field = Class.forName("com.gezgin.checkin.VisitMapRepository").getDeclaredField("CITY_GROUPS");
        field.setAccessible(true);
        return "SELECT * FROM (" + field.get(null) + ") c ORDER BY visit_sum DESC, last_visit_at DESC LIMIT 1";
    }

    private void generate(UUID target) {
        jdbc.update("""
                INSERT INTO place (id, provider, external_id, name, name_normalized, search_text, category_code, latitude, longitude,
                                   admin_area, province_code, country_code, last_synced_at, created_at)
                SELECT gen_random_uuid(), 'GOOGLE', 'bulk-' || g, 'Bulk ' || g, 'bulk ' || g, 'bulk ' || g,
                       (SELECT code FROM place_category ORDER BY code OFFSET (g % 16) LIMIT 1), 36 + random(), 28 + random() * 10,
                       'Area ' || (g % 40), CASE WHEN g % 5 <> 0 THEN lpad(((g % 81) + 1)::text, 2, '0') END,
                       CASE WHEN g % 5 = 0 THEN 'DE' ELSE 'TR' END, now(), now()
                  FROM generate_series(1, 300) g""");
        jdbc.update("""
                INSERT INTO user_account (id, email, username, password_hash, role, email_verified_at, created_at, updated_at)
                SELECT gen_random_uuid(), 'bulk' || g || '@scale.test', 'b' || g, 'x', 'USER', now(), now(), now()
                  FROM generate_series(1, ?) g""", USERS);
        jdbc.update("""
                INSERT INTO user_stats (user_id, total_points, checkin_count)
                SELECT id, (random() * 5000)::int, 60 FROM user_account WHERE email LIKE '%@scale.test'""");
        jdbc.update("""
                INSERT INTO user_monthly_points (user_id, month, points, last_changed_at)
                SELECT id, '2026-01', (random() * 800)::int, now() FROM user_account WHERE email LIKE '%@scale.test'""");
        jdbc.update("""
                INSERT INTO checkin (id, user_id, place_id, client_request_id, device_lat, device_lng, device_accuracy_m, device_mocked,
                                     distance_m, scoring_eligible, created_at)
                SELECT gen_random_uuid(), u.id, p.id, gen_random_uuid(), 0, 0, 5, false, 0, true,
                       timestamptz '2025-01-01' + random() * interval '400 days'
                  FROM (SELECT id FROM user_account WHERE email LIKE '%@scale.test') u
                       CROSS JOIN LATERAL (SELECT id FROM place WHERE external_id LIKE 'bulk-%' ORDER BY random() LIMIT 60) p""");
        jdbc.update("""
                INSERT INTO checkin (id, user_id, place_id, client_request_id, device_lat, device_lng, device_accuracy_m, device_mocked,
                                     distance_m, scoring_eligible, created_at)
                SELECT gen_random_uuid(), ?, p.id, gen_random_uuid(), 0, 0, 5, false, 0, true,
                       timestamptz '2025-01-01' + random() * interval '400 days'
                  FROM place p CROSS JOIN generate_series(1, 10) WHERE p.external_id LIKE 'bulk-%'""", target);
        jdbc.update("""
                INSERT INTO user_place_visit (user_id, place_id, visit_count, first_visit_at, last_visit_at)
                SELECT user_id, place_id, count(*), min(created_at), max(created_at) FROM checkin GROUP BY user_id, place_id""");
        jdbc.execute("ANALYZE");
    }

    @Test
    void everyStatementIsDrivenByTheKeyOfTheUser_P5_06() throws Exception {
        TestUser user = createSignedInUser();
        generate(user.id());
        Map<String, Object> params = Map.of("user", user.id(), "month", "2026-01", "zone", "Europe/Istanbul");

        String counters = plan("counters", StatisticsRepository.COUNTERS, params);
        String monthly = plan("monthly points", StatisticsRepository.MONTHLY_POINTS, params);
        String place = plan("most visited place", StatisticsRepository.MOST_VISITED_PLACE, params);
        String city = plan("most visited city (groups)", citySql(), params);
        String streak = plan("longest streak", StatisticsRepository.LONGEST_STREAK, params);
        String categories = plan("categories", StatisticsRepository.CATEGORIES, params);
        String provinces = plan("provinces", StatisticsRepository.PROVINCES, params);

        assertThat(counters).contains("user_stats_pkey").doesNotContain("Seq Scan on user_stats");
        assertThat(monthly).contains("user_monthly_points_pkey").doesNotContain("Seq Scan on user_monthly_points");
        // The visit statements start from the user's range of the primary key; the join reaches each place by its primary key or, when
        // the planner finds that cheaper at 300 places, reads the small place table once; the large tables are never scanned sequentially.
        Stream.of(place, city, categories, provinces).forEach(plan ->
                assertThat(plan).contains("user_place_visit_pkey").doesNotContain("Seq Scan on user_place_visit"));
        // The streak reads the user's check-ins through an index that starts with the user (the planner may take any of the three, all start with user_id).
        assertThat(streak).doesNotContain("Seq Scan on checkin");
        assertThat(List.of("ix_checkin_user_created", "ix_checkin_user_place_created", "uq_checkin_user_request").stream().anyMatch(streak::contains))
                .as("an index of checkin that starts with user_id").isTrue();
    }
}
