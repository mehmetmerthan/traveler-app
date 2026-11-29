package com.gezgin.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.gamification.MonthlyClose;
import com.gezgin.identity.AccountAdmin;
import com.gezgin.support.GraphQlResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** ADM-7, ADM-8, BR-20.3: the monthly archive and the usage statistics, on controlled data and with their plans checked. */
class AdminStatsIT extends AdminTestBase {

    static final Instant AFTER_JANUARY = Instant.parse("2026-01-31T21:10:00Z");

    @Autowired
    MonthlyClose close;

    @Autowired
    TransactionTemplate transaction;

    private void monthPoints(TestUser user, int points, Instant at) {
        jdbc.update("INSERT INTO user_monthly_points (user_id, month, points, last_changed_at) VALUES (?, '2026-01', ?, ?)",
                user.id(), points, Timestamp.from(at));
        jdbc.update("UPDATE user_stats SET total_points = ?, points_last_changed_at = ? WHERE user_id = ?", points,
                Timestamp.from(at), user.id());
    }

    // ---- the monthly archive (ADM-7) --------------------------------------------------------------------

    @Test
    void theArchiveListsClosedMonthsAndTheFrozenRankingNotTheLiveOne_ADM7() {
        TestUser first = createSignedInUser();
        TestUser second = createSignedInUser();
        TestUser third = createSignedInUser();
        monthPoints(first, 300, Instant.parse("2026-01-10T10:00:00Z"));
        monthPoints(second, 200, Instant.parse("2026-01-11T10:00:00Z"));
        monthPoints(third, 100, Instant.parse("2026-01-12T10:00:00Z"));
        clock.set(AFTER_JANUARY);
        assertThat(close.closeDueMonths()).containsExactly("2026-01");
        // Points that arrive after the freeze do not change the archive.
        jdbc.update("UPDATE user_monthly_points SET points = 999 WHERE user_id = ?", third.id());

        GraphQlResponse months = adminOk("{ adminClosedMonths { month finalizedAt rankedUsers } }", Map.of());
        assertThat(months.<List<String>>path("$.data.adminClosedMonths[*].month")).containsExactly("2026-01");
        assertThat((Integer) months.path("$.data.adminClosedMonths[0].rankedUsers")).isEqualTo(3);
        assertThat(months.<String>path("$.data.adminClosedMonths[0].finalizedAt")).isEqualTo("2026-01-31T21:10:00.000Z");

        String query = """
                query($m: String!, $first: Int, $after: String) { adminMonthlyLeaderboard(month: $m, first: $first, after: $after) {
                    month { month rankedUsers } edges { cursor node { rank userId username firstName lastName points lastChangedAt } }
                    pageInfo { hasNextPage endCursor } } }""";
        Map<String, Object> variables = new HashMap<>();
        variables.put("m", "2026-01");
        GraphQlResponse all = adminOk(query, variables);
        assertThat(all.<List<Integer>>path("$.data.adminMonthlyLeaderboard.edges[*].node.rank")).containsExactly(1, 2, 3);
        assertThat(all.<List<Integer>>path("$.data.adminMonthlyLeaderboard.edges[*].node.points")).containsExactly(300, 200, 100);
        assertThat(all.<List<String>>path("$.data.adminMonthlyLeaderboard.edges[*].node.userId"))
                .containsExactly(first.id().toString(), second.id().toString(), third.id().toString());

        variables.put("first", 2);
        GraphQlResponse page = adminOk(query, variables);
        assertThat(page.<List<Integer>>path("$.data.adminMonthlyLeaderboard.edges[*].node.rank")).containsExactly(1, 2);
        assertThat((Boolean) page.path("$.data.adminMonthlyLeaderboard.pageInfo.hasNextPage")).isTrue();
        variables.put("after", page.path("$.data.adminMonthlyLeaderboard.pageInfo.endCursor"));
        assertThat(adminOk(query, variables).<List<Integer>>path("$.data.adminMonthlyLeaderboard.edges[*].node.rank"))
                .containsExactly(3);

        // After an account deletion the row stays and the identity is gone (BR-16.11).
        jdbc.update("DELETE FROM user_account WHERE id = ?", second.id());
        variables.remove("first");
        variables.remove("after");
        GraphQlResponse deleted = adminOk(query, variables);
        assertThat(deleted.<Integer>path("$.data.adminMonthlyLeaderboard.edges[1].node.rank")).isEqualTo(2);
        assertThat(deleted.<String>path("$.data.adminMonthlyLeaderboard.edges[1].node.userId")).isNull();
        assertThat(deleted.<String>path("$.data.adminMonthlyLeaderboard.edges[1].node.username")).isNull();
        assertThat(count("SELECT count(*) FROM admin_audit_log")).as("reads are not audited").isZero();
    }

    @Test
    void anOpenOrUnknownOrMalformedMonthIsRejected_ADM7() {
        String query = "query($m: String!, $first: Int) { adminMonthlyLeaderboard(month: $m, first: $first) { edges { cursor } } }";
        Map<String, Object> open = new HashMap<>();
        open.put("m", "2026-01");
        assertThat(admin(query, open).errorCode()).as("an open month has no frozen ranking").isEqualTo("NOT_FOUND");
        open.put("m", "2026-13");
        assertThat(violations(admin(query, open))).containsExactly("month/Format");
        open.put("m", "2026-01");
        open.put("first", 201);
        assertThat(violations(admin(query, open))).containsExactly("first/Range");
        open.put("first", 0);
        assertThat(violations(admin(query, open))).containsExactly("first/Range");
    }

    // ---- usage statistics (ADM-8) -------------------------------------------------------------------------

    private UUID checkInRow(TestUser user, UUID place, Instant at, boolean deleted) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO checkin (id, user_id, place_id, client_request_id, device_lat, device_lng, device_accuracy_m,
                                     device_mocked, distance_m, scoring_eligible, created_at, deleted_at)
                VALUES (?, ?, ?, ?, 41, 29, 10, FALSE, 0, TRUE, ?, ?)""", id, user.id(), place, UUID.randomUUID(),
                OffsetDateTime.ofInstant(at, ZoneOffset.UTC), deleted ? OffsetDateTime.ofInstant(at, ZoneOffset.UTC) : null);
        return id;
    }

    private void created(TestUser user, Instant at) {
        jdbc.update("UPDATE user_account SET created_at = ? WHERE id = ?", OffsetDateTime.ofInstant(at, ZoneOffset.UTC), user.id());
    }

    private void sessionAt(TestUser user, Instant at) {
        jdbc.update("UPDATE user_session SET created_at = ?, last_used_at = ? WHERE user_id = ?",
                OffsetDateTime.ofInstant(at, ZoneOffset.UTC), OffsetDateTime.ofInstant(at, ZoneOffset.UTC), user.id());
    }

    @Test
    void theUsageStatisticsAreRightOnAControlledDataset_ADM8() {
        Instant now = clock.instant();
        UUID place = place();
        TestUser old = createSignedInUser();
        TestUser recent = createSignedInUser();
        TestUser unverified = createSignedInUser();
        TestUser suspended = createSignedInUser();
        created(old, now.minus(Duration.ofDays(40)));
        created(recent, now.minus(Duration.ofDays(10)));
        created(unverified, now.minus(Duration.ofDays(5)));
        created(suspended, now.minus(Duration.ofDays(2)));
        jdbc.update("UPDATE user_account SET email_verified_at = NULL WHERE id = ?", unverified.id());
        jdbc.update("UPDATE user_account SET suspended_at = now() WHERE id = ?", suspended.id());
        // Sessions: only the administrator and "recent" have one in the window; the others' are old; "unverified" has none.
        sessionAt(old, now.minus(Duration.ofDays(40)));
        sessionAt(recent, now.minus(Duration.ofDays(3)));
        jdbc.update("DELETE FROM user_session WHERE user_id = ?", unverified.id());
        sessionAt(suspended, now.minus(Duration.ofDays(40)));
        // Check-ins: "suspended" has one inside and one outside the window, "old" has a deleted one inside, "recent" one inside.
        checkInRow(suspended, place, now.minus(Duration.ofDays(1)), false);
        checkInRow(suspended, place, now.minus(Duration.ofDays(45)), false);
        checkInRow(old, place, now.minus(Duration.ofDays(1)), true);
        checkInRow(recent, place, now.minus(Duration.ofDays(5)), false);

        String query = """
                query($from: DateTime, $to: DateTime) { adminUsageStats(from: $from, to: $to) {
                    from to users { total verified suspended newInPeriod } checkIns { total inPeriod } activeUsers } }""";
        Map<String, Object> variables = new HashMap<>();
        variables.put("from", now.minus(Duration.ofDays(30)).toString());
        variables.put("to", now.plus(Duration.ofHours(1)).toString());
        GraphQlResponse response = adminOk(query, variables);
        Map<String, Object> stats = response.path("$.data.adminUsageStats");
        // The administrator is an account too: five accounts, one unverified, one suspended; the new ones are the administrator
        // (created now) and the three created inside the window.
        assertThat(response.<Map<String, Object>>path("$.data.adminUsageStats.users"))
                .containsEntry("total", 5).containsEntry("verified", 4).containsEntry("suspended", 1)
                .containsEntry("newInPeriod", 4);
        // Three existing check-ins in all (the deleted one does not count), two of them inside the window.
        assertThat(response.<Map<String, Object>>path("$.data.adminUsageStats.checkIns")).containsEntry("total", 3)
                .containsEntry("inPeriod", 2);
        // Active: the administrator and "recent" by session, "suspended" by check-in; "old" has only a deleted check-in.
        assertThat(stats.get("activeUsers")).isEqualTo(3);
        assertThat((String) stats.get("from")).isEqualTo(now.minus(Duration.ofDays(30)).toString().replace("Z", ".000Z"));
        assertThat(audit("USER_SUSPEND")).isZero();
        assertThat(count("SELECT count(*) FROM admin_audit_log")).isZero();

        // A user counted by a session and by a check-in is counted once.
        checkInRow(recent, place, now.minus(Duration.ofDays(2)), false);
        assertThat(adminOk(query, variables).<Integer>path("$.data.adminUsageStats.activeUsers")).isEqualTo(3);
        // The default window is the last 30 days up to now.
        Map<String, Object> none = new HashMap<>();
        GraphQlResponse defaults = adminOk(query, none);
        assertThat(defaults.<String>path("$.data.adminUsageStats.to")).isEqualTo("2026-01-15T10:00:00.000Z");
        assertThat(defaults.<String>path("$.data.adminUsageStats.from")).isEqualTo("2025-12-16T10:00:00.000Z");
        assertThat(defaults.<Integer>path("$.data.adminUsageStats.users.newInPeriod")).isEqualTo(3);
    }

    @Test
    void theStatisticsWindowIsValidated_ADM8() {
        String query = "query($from: DateTime, $to: DateTime) { adminUsageStats(from: $from, to: $to) { activeUsers } }";
        Map<String, Object> backwards = new HashMap<>();
        backwards.put("from", "2026-01-10T00:00:00Z");
        backwards.put("to", "2026-01-01T00:00:00Z");
        assertThat(violations(admin(query, backwards))).containsExactly("to/Window");
        Map<String, Object> tooLong = new HashMap<>();
        tooLong.put("from", "2024-01-01T00:00:00Z");
        tooLong.put("to", "2026-01-01T00:00:00Z");
        assertThat(violations(admin(query, tooLong))).containsExactly("from/Window");
        Map<String, Object> offset = new HashMap<>();
        offset.put("from", "2026-01-01T00:00:00+03:00");
        assertThat(admin(query, offset).errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void theStatisticsWindowOf366DaysIsAcceptedAndOneSecondMoreIsRefused_ADM8() {
        String query = "query($from: DateTime, $to: DateTime) { adminUsageStats(from: $from, to: $to) { activeUsers } }";
        Instant from = Instant.parse("2025-01-01T00:00:00Z");
        Map<String, Object> exact = new HashMap<>();
        exact.put("from", from.toString());
        exact.put("to", from.plus(Duration.ofDays(366)).toString());
        assertThat(adminOk(query, exact).<Integer>path("$.data.adminUsageStats.activeUsers")).isNotNull();
        Map<String, Object> over = new HashMap<>();
        over.put("from", from.toString());
        over.put("to", from.plus(Duration.ofDays(366)).plusSeconds(1).toString());
        assertThat(violations(admin(query, over))).containsExactly("from/Window");
    }

    // ---- the plans (EXPLAIN) ------------------------------------------------------------------------------

    /** The plan of a statement with sequential scans switched off, so that an index that can serve it shows up. */
    private String plan(String sql, Object... args) {
        return transaction.execute(status -> {
            jdbc.execute("SET LOCAL enable_seqscan = off");
            StringBuilder plan = new StringBuilder();
            for (String line : jdbc.queryForList("EXPLAIN " + sql, String.class, args)) {
                plan.append(line).append('\n');
            }
            return plan.toString();
        });
    }

    @Test
    void everyPeriodStatementIsServedByAnIndex_ADM8() {
        Timestamp from = Timestamp.from(Instant.parse("2026-01-01T00:00:00Z"));
        Timestamp to = Timestamp.from(Instant.parse("2026-02-01T00:00:00Z"));
        String active = AccountAdmin.ACTIVE_USERS.replace(":from", "?").replace(":to", "?");
        String plan = plan(active, from, to, from, to);
        assertThat(plan).contains("ix_user_session_created").doesNotContain("Seq Scan");
        assertThat(plan).as("the check-in branch is an index scan, whichever of the check-in indexes the planner prefers")
                .containsPattern("Index (Only )?Scan using ix_checkin_[a-z_]+ on checkin");

        assertThat(plan("SELECT count(*) FROM user_account WHERE created_at >= ? AND created_at < ?", from, to))
                .contains("ix_user_account_created").doesNotContain("Seq Scan");
        assertThat(plan("SELECT count(*) FROM checkin WHERE deleted_at IS NULL AND created_at >= ? AND created_at < ?", from, to))
                .containsPattern("Index (Only )?Scan using ix_checkin_[a-z_]+ on checkin").doesNotContain("Seq Scan");
        // The report list, the flagged list and the feedback list read through their indexes, newest first.
        assertThat(plan("SELECT id FROM report WHERE status = 'OPEN' ORDER BY created_at DESC, id DESC LIMIT 21"))
                .contains("ix_report_status_created").doesNotContain("Seq Scan").doesNotContain("Sort");
        assertThat(plan("SELECT id FROM checkin WHERE moderation_flag IS NOT NULL AND deleted_at IS NULL"
                + " ORDER BY created_at DESC, id DESC LIMIT 21")).contains("ix_checkin_flagged_page").doesNotContain("Seq Scan")
                .doesNotContain("Sort");
        assertThat(plan("SELECT id FROM feedback ORDER BY created_at DESC, id DESC LIMIT 21")).contains("ix_feedback_created")
                .doesNotContain("Seq Scan");
        assertThat(plan("SELECT id FROM admin_audit_log ORDER BY created_at DESC, id DESC LIMIT 21"))
                .contains("ix_admin_audit_created").doesNotContain("Seq Scan");
    }

    @Test
    void theStatementsRunOnAnEmptyAndOnAFilledDatabaseAlike_ADM8() {
        JdbcTemplate plain = jdbc;
        assertThat(plain.queryForObject("SELECT count(*) FROM admin_audit_log", Integer.class)).isZero();
        // The administrator's session was started at the clock's time: it counts once the window has moved past it.
        clock.advance(Duration.ofHours(1));
        GraphQlResponse response = adminOk("{ adminUsageStats { users { total } checkIns { total inPeriod } activeUsers } }", Map.of());
        assertThat(response.<Integer>path("$.data.adminUsageStats.checkIns.total")).isZero();
        assertThat(response.<Integer>path("$.data.adminUsageStats.activeUsers")).isEqualTo(1);
    }
}
