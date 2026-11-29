package com.gezgin.gamification;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.gamification.GamificationViews.LeaderboardAudience;
import com.gezgin.gamification.GamificationViews.LeaderboardPeriod;
import com.gezgin.support.GraphQlResponse;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * The ranking queries on a generated data set of 10 000 users (P5-05 acceptance): the plans are read with {@code EXPLAIN (ANALYZE,
 * BUFFERS)} and must use the ranking indexes; the plans are printed so that DATA_MODEL section 10 can quote them. The data is made
 * in SQL in one test (the isolation of {@code cleanDatabase} would delete it between tests) and is removed by the next test's
 * cleanup.
 */
class LeaderboardIndexIT extends LeaderboardTestBase {

    private static final int USERS = 10_000;

    private NamedParameterJdbcTemplate named() {
        return new NamedParameterJdbcTemplate(jdbc.getDataSource());
    }

    private String plan(String title, String sql, Map<String, Object> params) {
        List<String> lines = named().queryForList("EXPLAIN (ANALYZE, BUFFERS, COSTS OFF, TIMING OFF) " + sql, params, String.class);
        String plan = String.join("\n", lines);
        System.out.println("=== PLAN " + title + "\n" + plan);
        return plan;
    }

    /** The follow lookup uses an index of user_follow (either equivalent one) and the ranked table is reached by an index, never sequentially. */
    private static void assertFollowIndexAndRankedTableIndex(String plan, String table, String... indexes) {
        assertThat(plan).doesNotContain("Seq Scan on user_follow").doesNotContain("Seq Scan on " + table);
        assertThat(java.util.stream.Stream.of("user_follow_pkey", "ix_user_follow_follower").anyMatch(plan::contains))
                .as("an index of user_follow in the plan").isTrue();
        assertThat(java.util.stream.Stream.of(indexes).anyMatch(plan::contains)).as("an index of " + table).isTrue();
    }

    private void generate(TestUser viewer) {
        jdbc.update("""
                INSERT INTO user_account (id, email, username, password_hash, role, email_verified_at, suspended_at, created_at,
                                          updated_at)
                SELECT gen_random_uuid(), 'bulk' || g || '@scale.test', 'b' || g, 'x', 'USER', now(),
                       CASE WHEN g % 100 = 0 THEN now() END, now(), now()
                  FROM generate_series(1, ?) g""", USERS);
        jdbc.update("""
                INSERT INTO user_profile (user_id, first_name, last_name, language, created_at, updated_at)
                SELECT id, 'Bulk', 'User', 'TR', now(), now() FROM user_account WHERE email LIKE '%@scale.test'""");
        // Total points: 0 for one in ten users, else spread over 1 to 5000 (many ties); the time spreads over thirty days.
        jdbc.update("""
                INSERT INTO user_stats (user_id, total_points, points_last_changed_at)
                SELECT id, CASE WHEN random() < 0.1 THEN 0 ELSE 1 + (random() * 4999)::int END,
                       timestamptz '2026-01-01' + random() * interval '30 days'
                  FROM user_account WHERE email LIKE '%@scale.test'""");
        jdbc.update("""
                INSERT INTO user_monthly_points (user_id, month, points, last_changed_at)
                SELECT id, '2026-01', (random() * 800)::int, timestamptz '2026-01-01' + random() * interval '14 days'
                  FROM user_account WHERE email LIKE '%@scale.test' AND random() < 0.8""");
        // Everybody follows three others (the follow table has a realistic size and spread), the viewer follows 300, blocked 20 and is blocked by 20.
        jdbc.update("""
                INSERT INTO user_follow (follower_id, followee_id, created_at)
                SELECT a.id, b.id, now()
                  FROM generate_series(1, ?) g CROSS JOIN (VALUES (1), (6), (12)) o(k)
                  JOIN user_account a ON lower(a.username) = 'b' || g
                  JOIN user_account b ON lower(b.username) = 'b' || ((g + o.k - 1) % ? + 1)""", USERS, USERS);
        jdbc.update("""
                INSERT INTO user_follow (follower_id, followee_id, created_at)
                SELECT ?, id, now() FROM user_account WHERE email LIKE '%@scale.test' ORDER BY id LIMIT 300""", viewer.id());
        jdbc.update("""
                INSERT INTO user_block (blocker_id, blocked_id, created_at)
                SELECT ?, id, now() FROM (SELECT id FROM user_account WHERE email LIKE '%@scale.test' ORDER BY id DESC LIMIT 20) b""",
                viewer.id());
        jdbc.update("""
                INSERT INTO user_block (blocker_id, blocked_id, created_at)
                SELECT id, ?, now() FROM (SELECT id FROM user_account WHERE email LIKE '%@scale.test' ORDER BY id DESC OFFSET 20 LIMIT 20) b""",
                viewer.id());
        // The viewer sits near the top of both rankings.
        jdbc.update("UPDATE user_stats SET total_points = 4990, points_last_changed_at = '2026-01-10T00:00:00Z' WHERE user_id = ?", viewer.id());
        jdbc.update("INSERT INTO user_monthly_points (user_id, month, points, last_changed_at) VALUES (?, '2026-01', 790,"
                + " '2026-01-10T00:00:00Z')", viewer.id());
        for (String table : List.of("user_account", "user_profile", "user_stats", "user_monthly_points", "user_follow", "user_block")) {
            jdbc.execute("ANALYZE " + table);
        }
    }

    @Test
    void theRankingQueriesUseTheirIndexesOnTenThousandUsers() {
        TestUser viewer = createSignedInUser();
        long started = System.nanoTime();
        generate(viewer);
        System.out.println("=== generated " + USERS + " users in " + (System.nanoTime() - started) / 1_000_000 + " ms");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM user_account", Integer.class)).isEqualTo(USERS + 1);

        Map<String, Object> first = Map.of("viewer", viewer.id(), "month", "2026-01", "limit", 51);
        Map<String, Object> afterCursor = Map.of("viewer", viewer.id(), "month", "2026-01", "limit", 51, "cp", 400, "ct",
                Timestamp.valueOf("2026-01-05 00:00:00"), "cid", UUID.fromString("80000000-0000-0000-0000-000000000000"));
        Map<String, Object> position = Map.of("viewer", viewer.id(), "month", "2026-01", "p", 600, "t",
                Timestamp.valueOf("2026-01-05 00:00:00"), "id", viewer.id());

        // The global pages: an index scan in ranking order that stops after the page.
        String monthPage = plan("GLOBAL THIS_MONTH first page",
                LeaderboardRepository.pageSql(LeaderboardAudience.GLOBAL, LeaderboardPeriod.THIS_MONTH, false), first);
        String monthDeep = plan("GLOBAL THIS_MONTH page after a cursor",
                LeaderboardRepository.pageSql(LeaderboardAudience.GLOBAL, LeaderboardPeriod.THIS_MONTH, true), afterCursor);
        String allPage = plan("GLOBAL ALL_TIME first page",
                LeaderboardRepository.pageSql(LeaderboardAudience.GLOBAL, LeaderboardPeriod.ALL_TIME, false), first);
        String allDeep = plan("GLOBAL ALL_TIME page after a cursor",
                LeaderboardRepository.pageSql(LeaderboardAudience.GLOBAL, LeaderboardPeriod.ALL_TIME, true), afterCursor);
        for (String plan : List.of(monthPage, monthDeep)) {
            assertThat(plan).contains("ix_user_monthly_points_rank").doesNotContain("Seq Scan on user_monthly_points");
        }
        for (String plan : List.of(allPage, allDeep)) {
            assertThat(plan).contains("ix_user_stats_rank").doesNotContain("Seq Scan on user_stats");
        }
        // The friends pages: the viewer's follow rows, then each friend by primary key; no scan of the big tables.
        String friendsMonth = plan("FRIENDS THIS_MONTH first page",
                LeaderboardRepository.pageSql(LeaderboardAudience.FRIENDS, LeaderboardPeriod.THIS_MONTH, false), first);
        String friendsAll = plan("FRIENDS ALL_TIME first page",
                LeaderboardRepository.pageSql(LeaderboardAudience.FRIENDS, LeaderboardPeriod.ALL_TIME, false), first);
        assertFollowIndexAndRankedTableIndex(friendsMonth, "user_monthly_points", "user_monthly_points_pkey", "ix_user_monthly_points_rank");
        assertFollowIndexAndRankedTableIndex(friendsAll, "user_stats", "user_stats_pkey", "ix_user_stats_rank");

        // The viewer's rank: the rows ahead of the viewer's own position on the ranking index (the viewer is near the top).
        String ahead = plan("GLOBAL THIS_MONTH viewer rank (rows ahead)",
                LeaderboardRepository.countAheadSql(LeaderboardAudience.GLOBAL, LeaderboardPeriod.THIS_MONTH),
                Map.of("viewer", viewer.id(), "month", "2026-01", "p", 790, "t", Timestamp.valueOf("2026-01-10 03:00:00"), "id",
                        viewer.id()));
        String aheadAll = plan("GLOBAL ALL_TIME viewer rank (rows ahead)",
                LeaderboardRepository.countAheadSql(LeaderboardAudience.GLOBAL, LeaderboardPeriod.ALL_TIME),
                Map.of("viewer", viewer.id(), "p", 4990, "t", Timestamp.valueOf("2026-01-10 03:00:00"), "id", viewer.id()));
        assertThat(ahead).contains("ix_user_monthly_points_rank");
        assertThat(aheadAll).contains("ix_user_stats_rank");
        String friendsAhead = plan("FRIENDS THIS_MONTH viewer rank (rows ahead)",
                LeaderboardRepository.countAheadSql(LeaderboardAudience.FRIENDS, LeaderboardPeriod.THIS_MONTH), position);
        assertFollowIndexAndRankedTableIndex(friendsAhead, "user_monthly_points", "user_monthly_points_pkey", "ix_user_monthly_points_rank");
        // A viewer in the middle of the ranking: the planner may prefer reading the table; recorded for the documentation.
        plan("GLOBAL THIS_MONTH viewer rank for a mid-table viewer", LeaderboardRepository.countAheadSql(
                LeaderboardAudience.GLOBAL, LeaderboardPeriod.THIS_MONTH), Map.of("viewer", viewer.id(), "month", "2026-01", "p", 400,
                "t", Timestamp.valueOf("2026-01-05 00:00:00"), "id", viewer.id()));

        // The answers are right on the large set: the viewer's rank equals one plus the visible users ahead, counted independently.
        for (String[] view : new String[][] {{"GLOBAL", "THIS_MONTH"}, {"GLOBAL", "ALL_TIME"}, {"FRIENDS", "THIS_MONTH"},
                {"FRIENDS", "ALL_TIME"}}) {
            GraphQlResponse response = board(viewer, view[0], view[1], 50, null);
            assertThat(response.value("$.errors")).as(response.body()).isNull();
            boolean month = view[1].equals("THIS_MONTH");
            String friends = view[0].equals("FRIENDS")
                    ? " AND (s.user_id = :viewer OR s.user_id IN (SELECT followee_id FROM user_follow WHERE follower_id = :viewer))"
                    : "";
            Integer expected = named().queryForObject("SELECT 1 + count(*) FROM " + (month ? "user_monthly_points s" : "user_stats s")
                    + " JOIN user_account a ON a.id = s.user_id WHERE " + (month ? "s.month = '2026-01' AND s.points > 0 AND (s.points > 790 OR (s.points = 790 AND (s.last_changed_at,"
                            + " s.user_id) < (timestamptz '2026-01-10T00:00:00Z', :viewer)))" : "s.total_points > 0 AND (s.total_points > 4990 OR"
                            + " (s.total_points = 4990 AND (COALESCE(s.points_last_changed_at, to_timestamp(0)), s.user_id) <"
                            + " (timestamptz '2026-01-10T00:00:00Z', :viewer)))")
                    + " AND a.suspended_at IS NULL AND a.email_verified_at IS NOT NULL" + friends
                    + " AND NOT EXISTS (SELECT 1 FROM user_block b WHERE (b.blocker_id = :viewer AND b.blocked_id = s.user_id)"
                    + " OR (b.blocked_id = :viewer AND b.blocker_id = s.user_id))", Map.of("viewer", viewer.id()), Integer.class);
            assertThat((Integer) response.path("$.data.leaderboard.viewer.rank")).as(String.join("/", view)).isEqualTo(expected);
            assertThat((List<?>) response.path("$.data.leaderboard.edges")).hasSize(50);
            // The first rows are in rank order 1..50.
            assertThat(ranks(response)).containsExactlyElementsOf(java.util.stream.IntStream.rangeClosed(1, 50).boxed().toList());
        }
    }
}
