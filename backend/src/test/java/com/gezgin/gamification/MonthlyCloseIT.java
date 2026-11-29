package com.gezgin.gamification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gezgin.checkin.PointReason;
import com.gezgin.gamification.LeaderboardArchive.ArchivePage;
import com.gezgin.testsupport.RecordingPushSender;
import com.gezgin.testsupport.TrackingPushExecutor;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The monthly close (BR-11, PRD section 22) on real PostgreSQL with the controlled clock: the freeze, the winner badges, the
 * notifications, idempotency, catch-up, the late-award decision and the two-connection races of the D-076 contract.
 */
class MonthlyCloseIT extends LeaderboardTestBase {

    /** Midnight of 1 February in Istanbul plus ten minutes: January is over and the grace period has passed. */
    static final Instant AFTER_JANUARY = Instant.parse("2026-01-31T21:10:00Z");

    @Autowired
    MonthlyClose close;

    @Autowired
    LeaderboardArchive archive;

    @Autowired
    PointLedger ledger;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Autowired
    RecordingPushSender pushes;

    @Autowired
    TrackingPushExecutor pushExecutor;

    @BeforeEach
    void resetPushes() {
        pushes.reset();
    }

    // ---- helpers -------------------------------------------------------------------------------

    /** A user with a real ledger award in January at {@code at}: the monthly row, the total and the tie-break time are the engine's. */
    private TestUser earner(int points, Instant at) {
        TestUser user = createSignedInUser();
        award(user, points, at);
        return user;
    }

    private UUID award(TestUser user, int points, Instant at) {
        UUID source = UUID.randomUUID();
        assertThat(ledger.award(user.id(), PointReason.CHECKIN_BASE, PointSourceType.CHECKIN, source.toString(), points, at))
                .isEqualTo(points);
        return source;
    }

    private List<Map<String, Object>> entries(String month) {
        return jdbc.queryForList("SELECT rank, user_id, points, last_changed_at FROM monthly_leaderboard_entry WHERE month = ?"
                + " ORDER BY rank", month);
    }

    private List<UUID> entryUsers(String month) {
        return jdbc.queryForList("SELECT user_id FROM monthly_leaderboard_entry WHERE month = ? ORDER BY rank", UUID.class, month);
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private List<String> winnerBadges(TestUser user, String month) {
        return jdbc.queryForList("SELECT b.code FROM earned_badge e JOIN badge b ON b.id = e.badge_id"
                + " WHERE e.user_id = ? AND e.month = ? ORDER BY b.code", String.class, user.id(), month);
    }

    private void assertTotalsMatchTheLedger(TestUser user) {
        assertThat(jdbc.queryForObject("SELECT total_points FROM user_stats WHERE user_id = ?", Long.class, user.id()))
                .isEqualTo(jdbc.queryForObject("SELECT COALESCE(sum(amount), 0) FROM point_transaction WHERE user_id = ?",
                        Long.class, user.id()));
        assertThat(jdbc.queryForList("SELECT month || '=' || points FROM user_monthly_points WHERE user_id = ? ORDER BY month",
                String.class, user.id())).containsExactlyElementsOf(jdbc.queryForList(
                        "SELECT affects_month || '=' || sum(amount) FROM point_transaction WHERE user_id = ? AND"
                                + " affects_month IS NOT NULL GROUP BY affects_month ORDER BY affects_month",
                        String.class, user.id()));
    }

    // ---- the freeze, the badges and the notifications (BR-11.2, BR-11.4, BR-11.5) -------------

    @Test
    void theCloseFreezesTheRankingGrantsTheWinnerBadgesAndNotifiesTheWinners_BR11_2_BR11_4_BR11_5() {
        TestUser first = earner(500, JANUARY);
        TestUser second = earner(400, JANUARY);
        TestUser third = earner(400, JANUARY.plusSeconds(5));
        TestUser fourth = earner(300, JANUARY);
        TestUser suspended = earner(900, JANUARY);
        suspend(suspended);
        TestUser neverRanked = createSignedInUser();
        jdbc.update("INSERT INTO push_token (token, user_id, platform, session_family_id, created_at, updated_at)"
                + " VALUES ('winner-token', ?, 'IOS', ?, now(), now())", first.id(), first.sessionId());
        clock.set(AFTER_JANUARY);

        assertThat(close.closeDueMonths()).containsExactly("2026-01");
        pushExecutor.awaitIdle();

        // The archive: dense ranks over the ranked users, the tie-break time kept; the suspended user is not ranked (BR-10.7).
        assertThat(entries("2026-01")).extracting(e -> e.get("rank"), e -> e.get("points"))
                .containsExactly(org.assertj.core.groups.Tuple.tuple(1, 500), org.assertj.core.groups.Tuple.tuple(2, 400),
                        org.assertj.core.groups.Tuple.tuple(3, 400), org.assertj.core.groups.Tuple.tuple(4, 300));
        assertThat(entryUsers("2026-01")).containsExactly(first.id(), second.id(), third.id(), fourth.id());
        assertThat(((Timestamp) entries("2026-01").get(2).get("last_changed_at")).toInstant()).isEqualTo(JANUARY.plusSeconds(5));
        assertThat(jdbc.queryForObject("SELECT finalized_at FROM monthly_close WHERE month = '2026-01'", Timestamp.class)
                .toInstant()).isEqualTo(AFTER_JANUARY);
        // The winner badges, once each, with their month and no points (BR-4.5), not counted in the collection.
        assertThat(winnerBadges(first, "2026-01")).containsExactly("MONTHLY_CHAMPION");
        assertThat(winnerBadges(second, "2026-01")).containsExactly("MONTHLY_SECOND");
        assertThat(winnerBadges(third, "2026-01")).containsExactly("MONTHLY_THIRD");
        assertThat(count("SELECT count(*) FROM earned_badge WHERE month = '2026-01'")).isEqualTo(3);
        assertThat(winnerBadges(fourth, "2026-01")).isEmpty();
        assertThat(winnerBadges(suspended, "2026-01")).isEmpty();
        assertThat(count("SELECT count(*) FROM point_transaction WHERE reason IN ('BADGE_STANDARD', 'BADGE_SPECIAL')")).isZero();
        assertThat(count("SELECT badge_count FROM user_stats WHERE user_id = ?", first.id())).isZero();
        // Nothing is reset (BR-11.5): the monthly rows and the totals are what they were.
        assertThat(count("SELECT points FROM user_monthly_points WHERE user_id = ? AND month = '2026-01'", first.id())).isEqualTo(500);
        assertThat(count("SELECT total_points FROM user_stats WHERE user_id = ?", first.id())).isEqualTo(500);
        assertTotalsMatchTheLedger(first);
        // MONTHLY_CHAMPION for the three winners with the month and the badge; no BADGE_EARNED (D-080).
        assertThat(jdbc.queryForList("SELECT recipient_id FROM notification WHERE type = 'MONTHLY_CHAMPION' AND month = '2026-01'"
                + " ORDER BY created_at, recipient_id", UUID.class)).containsExactlyInAnyOrder(first.id(), second.id(), third.id());
        assertThat(count("SELECT count(*) FROM notification WHERE type = 'MONTHLY_CHAMPION' AND badge_id IS NOT NULL")).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM notification WHERE type = 'BADGE_EARNED'")).isZero();
        assertThat(count("SELECT count(*) FROM notification WHERE recipient_id = ?", neverRanked.id())).isZero();
        // The push of a notification goes out after the commit.
        assertThat(pushes.sent).hasSize(1);
        assertThat(pushes.sent.get(0).token()).isEqualTo("winner-token");
    }

    @Test
    void theNotificationOfAWinnerIsTheBadgeOfTheirRankAndOpensTheLeaderboardOfTheMonth_BR11_4() {
        TestUser first = earner(500, JANUARY);
        clock.set(AFTER_JANUARY);
        close.closeDueMonths();

        var response = graphql("{ notifications { edges { node { type target month badge { code } } } } }", token(first));

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat((String) response.path("$.data.notifications.edges[0].node.type")).isEqualTo("MONTHLY_CHAMPION");
        assertThat((String) response.path("$.data.notifications.edges[0].node.target")).isEqualTo("LEADERBOARD");
        assertThat((String) response.path("$.data.notifications.edges[0].node.month")).isEqualTo("2026-01");
        assertThat((String) response.path("$.data.notifications.edges[0].node.badge.code")).isEqualTo("MONTHLY_CHAMPION");
    }

    @Test
    void theMonthsWinnerBadgesShowOnTheLeaderboardOfTheNextMonth_BR10_9_BR11_2() {
        TestUser champion = earner(500, JANUARY);
        TestUser viewer = createSignedInUser();
        clock.set(AFTER_JANUARY);
        close.closeDueMonths();
        month(champion, "2026-02", 20, AFTER_JANUARY.plusSeconds(60));
        clock.set(AFTER_JANUARY.plusSeconds(3600));

        var response = board(viewer, "GLOBAL", "THIS_MONTH");

        assertThat((String) response.path("$.data.leaderboard.month")).isEqualTo("2026-02");
        assertThat((String) response.path("$.data.leaderboard.edges[0].node.specialBadge.badge.code")).isEqualTo("MONTHLY_CHAMPION");
        assertThat((String) response.path("$.data.leaderboard.edges[0].node.specialBadge.month")).isEqualTo("2026-01");
    }

    // ---- fewer than three, empty (BR-11.6) -----------------------------------------------------

    @Test
    void withFewerThanThreeRankedUsersOnlyTheExistingRanksAreRewarded_BR11_6() {
        TestUser first = earner(500, JANUARY);
        TestUser second = earner(100, JANUARY);
        clock.set(AFTER_JANUARY);

        close.closeDueMonths();

        assertThat(entryUsers("2026-01")).containsExactly(first.id(), second.id());
        assertThat(count("SELECT count(*) FROM earned_badge WHERE month = '2026-01'")).isEqualTo(2);
        assertThat(winnerBadges(second, "2026-01")).containsExactly("MONTHLY_SECOND");
        assertThat(count("SELECT count(*) FROM notification WHERE type = 'MONTHLY_CHAMPION'")).isEqualTo(2);
    }

    @Test
    void aMonthWhereNobodyHasPointsIsClosedWithoutEntriesOrBadges_BR11_6() {
        TestUser user = createSignedInUser();
        month(user, "2026-01", 0, JANUARY);
        clock.set(AFTER_JANUARY);

        assertThat(close.closeDueMonths()).containsExactly("2026-01");

        assertThat(count("SELECT count(*) FROM monthly_close WHERE month = '2026-01'")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM monthly_leaderboard_entry")).isZero();
        assertThat(count("SELECT count(*) FROM earned_badge WHERE month IS NOT NULL")).isZero();
        assertThat(count("SELECT count(*) FROM notification")).isZero();
    }

    @Test
    void anInactiveWinnerBadgeIsSkippedButTheMonthIsStillClosed_BR11_6() {
        TestUser first = earner(500, JANUARY);
        jdbc.update("UPDATE badge SET active = FALSE WHERE code = 'MONTHLY_CHAMPION'");
        clock.set(AFTER_JANUARY);

        close.closeDueMonths();

        assertThat(entryUsers("2026-01")).containsExactly(first.id());
        assertThat(winnerBadges(first, "2026-01")).isEmpty();
        assertThat(count("SELECT count(*) FROM notification WHERE type = 'MONTHLY_CHAMPION'")).isZero();
    }

    // ---- when a month is closed (BR-11.1) -------------------------------------------------------

    @Test
    void aMonthIsClosedOnlyAfterItEndedInTheAppTimeZoneAndTheGracePeriod_BR11_1() {
        earner(500, JANUARY);

        clock.set(Instant.parse("2026-01-31T20:59:59Z"));
        assertThat(close.closeDueMonths()).as("the last second of January in Istanbul").isEmpty();
        clock.set(Instant.parse("2026-01-31T21:04:59Z"));
        assertThat(close.closeDueMonths()).as("midnight passed, the grace period has not").isEmpty();
        assertThatThrownBy(() -> close.closeMonth("2026-01")).isInstanceOf(IllegalArgumentException.class);
        assertThat(count("SELECT count(*) FROM monthly_close")).isZero();

        clock.set(Instant.parse("2026-01-31T21:05:00Z"));
        assertThat(close.closeDueMonths()).containsExactly("2026-01");
    }

    @Test
    void theRunningMonthIsNeverClosedAndABadMonthIsRefused_BR11_1() {
        clock.set(JANUARY);
        earner(500, JANUARY);

        assertThat(close.closeDueMonths()).isEmpty();
        assertThatThrownBy(() -> close.closeMonth("2026-01")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> close.closeMonth("2026-13")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> close.closeMonth(null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(count("SELECT count(*) FROM monthly_close")).isZero();
    }

    @Test
    void everyUnclosedPastMonthIsClosedInOrderAfterADowntime_BR11_1() {
        TestUser jan = earner(100, JANUARY);
        TestUser mar = createSignedInUser();
        award(mar, 70, Instant.parse("2026-03-10T10:00:00Z"));
        award(jan, 30, Instant.parse("2026-03-11T10:00:00Z"));
        TestUser may = createSignedInUser();
        award(may, 5, Instant.parse("2026-05-02T10:00:00Z"));
        clock.set(Instant.parse("2026-05-20T10:00:00Z"));

        List<String> closed = close.closeDueMonths();

        // February had no rows at all and is closed empty so that the sequence has no hole; May is still running.
        assertThat(closed).containsExactly("2026-01", "2026-02", "2026-03", "2026-04");
        assertThat(jdbc.queryForList("SELECT month FROM monthly_close ORDER BY month", String.class))
                .containsExactly("2026-01", "2026-02", "2026-03", "2026-04");
        assertThat(entryUsers("2026-03")).containsExactly(mar.id(), jan.id());
        assertThat(winnerBadges(jan, "2026-01")).containsExactly("MONTHLY_CHAMPION");
        assertThat(winnerBadges(jan, "2026-03")).containsExactly("MONTHLY_SECOND");
        assertThat(winnerBadges(mar, "2026-03")).containsExactly("MONTHLY_CHAMPION");
        assertThat(count("SELECT count(*) FROM monthly_leaderboard_entry WHERE month = '2026-02'")).isZero();
        assertThat(jdbc.queryForList("SELECT month FROM monthly_close ORDER BY finalized_at, month", String.class))
                .containsExactly("2026-01", "2026-02", "2026-03", "2026-04");
        // The repeat does nothing.
        assertThat(close.closeDueMonths()).isEmpty();
        assertThat(count("SELECT count(*) FROM earned_badge WHERE month IS NOT NULL")).isEqualTo(3);
    }

    // ---- idempotence (BR-11.3, BR-22.5) -------------------------------------------------------------

    @Test
    void closingAgainChangesNothingAndTheWinnersGetTheirBadgesOnce_BR11_3() {
        TestUser first = earner(500, JANUARY);
        earner(400, JANUARY);
        clock.set(AFTER_JANUARY);

        assertThat(close.closeMonth("2026-01")).isTrue();
        long entries = count("SELECT count(*) FROM monthly_leaderboard_entry");
        assertThat(close.closeMonth("2026-01")).isFalse();
        assertThat(close.closeDueMonths()).isEmpty();
        clock.set(AFTER_JANUARY.plusSeconds(86_400));
        assertThat(close.closeDueMonths()).isEmpty();

        assertThat(count("SELECT count(*) FROM monthly_close")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM monthly_leaderboard_entry")).isEqualTo(entries).isEqualTo(2);
        assertThat(winnerBadges(first, "2026-01")).containsExactly("MONTHLY_CHAMPION");
        assertThat(count("SELECT count(*) FROM earned_badge WHERE month = '2026-01'")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM notification WHERE type = 'MONTHLY_CHAMPION'")).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT finalized_at FROM monthly_close", Timestamp.class).toInstant())
                .isEqualTo(AFTER_JANUARY);
    }

    @Test
    void concurrentCloseRunsProduceOneArchiveAndOneSetOfBadges_BR11_3_BR22_5() throws Exception {
        List<TestUser> users = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            users.add(earner(600 - i * 50, JANUARY));
        }
        clock.set(AFTER_JANUARY);

        List<Callable<Object>> runs = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            runs.add(i % 2 == 0 ? () -> close.closeMonth("2026-01") : () -> close.closeDueMonths());
        }
        List<Object> results = concurrently(runs);

        assertThat(results.stream().filter(r -> Boolean.TRUE.equals(r)).count()).as("exactly one run closed the month")
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM monthly_close")).isEqualTo(1);
        assertThat(entryUsers("2026-01")).containsExactlyElementsOf(users.stream().map(TestUser::id).toList());
        assertThat(count("SELECT count(*) FROM earned_badge WHERE month = '2026-01'")).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM notification WHERE type = 'MONTHLY_CHAMPION'")).isEqualTo(3);
    }

    @Test
    void aCloseThatFailsLeavesNoMarkerNoEntriesNoBadgesAndNoNotifications_BR11_2() {
        TestUser first = earner(500, JANUARY);
        TestUser second = earner(400, JANUARY);
        clock.set(AFTER_JANUARY);
        // The badge of the second winner cannot be written: the whole month is undone, not half of it (BR-11.2, one transaction).
        jdbc.execute("CREATE OR REPLACE FUNCTION fail_monthly_second() RETURNS trigger AS $$ BEGIN"
                + " IF NEW.month IS NOT NULL AND NEW.user_id = '" + second.id() + "' THEN RAISE EXCEPTION 'injected'; END IF;"
                + " RETURN NEW; END $$ LANGUAGE plpgsql");
        jdbc.execute("CREATE TRIGGER trg_fail_monthly_second BEFORE INSERT ON earned_badge FOR EACH ROW"
                + " EXECUTE FUNCTION fail_monthly_second()");
        try {
            assertThatThrownBy(() -> close.closeDueMonths()).isInstanceOf(RuntimeException.class);
        } finally {
            jdbc.execute("DROP TRIGGER trg_fail_monthly_second ON earned_badge");
            jdbc.execute("DROP FUNCTION fail_monthly_second()");
        }

        assertThat(count("SELECT count(*) FROM monthly_close")).isZero();
        assertThat(count("SELECT count(*) FROM monthly_leaderboard_entry")).isZero();
        assertThat(count("SELECT count(*) FROM earned_badge WHERE month IS NOT NULL")).isZero();
        assertThat(count("SELECT count(*) FROM notification")).isZero();
        pushExecutor.awaitIdle();
        assertThat(pushes.sent).isEmpty();

        // The next run closes it completely.
        assertThat(close.closeDueMonths()).containsExactly("2026-01");
        assertThat(entryUsers("2026-01")).containsExactly(first.id(), second.id());
        assertThat(count("SELECT count(*) FROM earned_badge WHERE month = '2026-01'")).isEqualTo(2);
    }

    @Test
    void aFailingOlderMonthStopsTheCatchUpAndNoLaterMonthIsFinalizedBeforeIt_BR11_1() {
        TestUser user = earner(500, JANUARY);
        award(user, 300, Instant.parse("2026-02-10T10:00:00Z"));
        clock.set(Instant.parse("2026-03-05T10:00:00Z"));
        jdbc.execute("CREATE OR REPLACE FUNCTION fail_monthly_january() RETURNS trigger AS $$ BEGIN"
                + " IF NEW.month = '2026-01' THEN RAISE EXCEPTION 'injected'; END IF; RETURN NEW; END $$ LANGUAGE plpgsql");
        jdbc.execute("CREATE TRIGGER trg_fail_monthly_january BEFORE INSERT ON earned_badge FOR EACH ROW"
                + " EXECUTE FUNCTION fail_monthly_january()");
        try {
            assertThatThrownBy(() -> close.closeDueMonths()).isInstanceOf(RuntimeException.class);
        } finally {
            jdbc.execute("DROP TRIGGER trg_fail_monthly_january ON earned_badge");
            jdbc.execute("DROP FUNCTION fail_monthly_january()");
        }

        // February is not finalized before January: no marker, no entry, no badge for any month.
        assertThat(count("SELECT count(*) FROM monthly_close")).isZero();
        assertThat(count("SELECT count(*) FROM monthly_leaderboard_entry")).isZero();
        assertThat(count("SELECT count(*) FROM earned_badge WHERE month IS NOT NULL")).isZero();

        assertThat(close.closeDueMonths()).containsExactly("2026-01", "2026-02");
        assertThat(jdbc.queryForList("SELECT month FROM monthly_close ORDER BY finalized_at, month", String.class))
                .containsExactly("2026-01", "2026-02");
        assertThat(winnerBadges(user, "2026-01")).containsExactly("MONTHLY_CHAMPION");
        assertThat(winnerBadges(user, "2026-02")).containsExactly("MONTHLY_CHAMPION");
    }

    // ---- the ranking order of the archive (BR-10.4) -----------------------------------------------

    @Test
    void theFrozenRankingUsesTheTieBreakOfTheLiveOnesAndDenseRanks_BR10_4_BR10_5() {
        TestUser late = earner(100, JANUARY.plusSeconds(90));
        TestUser early = earner(100, JANUARY);
        TestUser sameOne = earner(100, JANUARY.plusSeconds(30));
        TestUser sameTwo = earner(100, JANUARY.plusSeconds(30));
        TestUser higher = earner(101, JANUARY.plusSeconds(500));
        clock.set(AFTER_JANUARY);

        close.closeDueMonths();

        List<String> expected = new ArrayList<>(List.of(higher.id().toString(), early.id().toString()));
        expected.addAll(sortedByIdText(List.of(sameOne, sameTwo)));
        expected.add(late.id().toString());
        assertThat(entryUsers("2026-01").stream().map(UUID::toString).toList()).containsExactlyElementsOf(expected);
        assertThat(jdbc.queryForList("SELECT rank FROM monthly_leaderboard_entry ORDER BY rank", Integer.class))
                .containsExactly(1, 2, 3, 4, 5);
    }

    // ---- the archive for the admin API ----------------------------------------------------------

    @Test
    void theArchiveReturnsTheFrozenRankingOfAClosedMonthInPages() {
        List<TestUser> users = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            users.add(earner(500 - i, JANUARY));
        }
        clock.set(AFTER_JANUARY);
        close.closeDueMonths();
        // What happens afterwards never reaches the frozen ranking.
        month(users.get(4), "2026-01", 9999, JANUARY.plusSeconds(1));

        ArchivePage first = archive.ranking("2026-01", 2, 0).orElseThrow();
        ArchivePage second = archive.ranking("2026-01", 2, 2).orElseThrow();
        ArchivePage last = archive.ranking("2026-01", 2, 4).orElseThrow();

        assertThat(first.entries()).extracting(LeaderboardArchive.ArchivedEntry::rank).containsExactly(1, 2);
        assertThat(first.hasNext()).isTrue();
        assertThat(first.month().month()).isEqualTo("2026-01");
        assertThat(first.month().rankedUsers()).isEqualTo(5);
        assertThat(first.month().finalizedAt()).isEqualTo(AFTER_JANUARY);
        assertThat(first.entries().get(0).userId()).isEqualTo(users.get(0).id());
        assertThat(first.entries().get(0).username()).isEqualTo(username(users.get(0)));
        assertThat(first.entries().get(0).points()).isEqualTo(500);
        assertThat(first.entries().get(0).firstName()).isEqualTo("Test");
        assertThat(second.entries()).extracting(LeaderboardArchive.ArchivedEntry::rank).containsExactly(3, 4);
        assertThat(last.entries()).extracting(LeaderboardArchive.ArchivedEntry::rank).containsExactly(5);
        assertThat(last.entries().get(0).points()).isEqualTo(496);
        assertThat(last.hasNext()).isFalse();
        assertThat(archive.closedMonths()).extracting(LeaderboardArchive.ClosedMonth::month).containsExactly("2026-01");
        assertThat(archive.ranking("2026-02", null, 0)).as("an open month has no frozen ranking").isEmpty();
        assertThatThrownBy(() -> archive.ranking("2026-1", null, 0)).isInstanceOf(com.gezgin.common.error.ValidationFailedException.class);
        assertThatThrownBy(() -> archive.ranking("2026-01", 0, 0)).isInstanceOf(com.gezgin.common.error.ValidationFailedException.class);
        assertThatThrownBy(() -> archive.ranking("2026-01", 201, 0)).isInstanceOf(com.gezgin.common.error.ValidationFailedException.class);
        assertThatThrownBy(() -> archive.ranking("2026-01", 10, -1)).isInstanceOf(com.gezgin.common.error.ValidationFailedException.class);
    }

    // ---- a late award (D-076: decision recorded in DATA_MODEL section 10) --------------------------

    @Test
    void anAwardForAClosedMonthIsRecordedAndCountedInTheTotalButNeverChangesTheMonth_BR6_4_BR11_2() {
        TestUser first = earner(500, JANUARY);
        TestUser newcomer = createSignedInUser();
        clock.set(AFTER_JANUARY);
        close.closeDueMonths();

        // A user with a row for the month, and one without a row at all.
        award(first, 70, JANUARY.plusSeconds(3));
        award(newcomer, 90, JANUARY.plusSeconds(4));

        assertThat(count("SELECT total_points FROM user_stats WHERE user_id = ?", first.id())).isEqualTo(570);
        assertThat(count("SELECT points FROM user_monthly_points WHERE user_id = ? AND month = '2026-01'", first.id())).isEqualTo(500);
        assertThat(count("SELECT total_points FROM user_stats WHERE user_id = ?", newcomer.id())).isEqualTo(90);
        assertThat(count("SELECT count(*) FROM user_monthly_points WHERE user_id = ?", newcomer.id())).isZero();
        assertThat(jdbc.queryForList("SELECT affects_month FROM point_transaction WHERE user_id = ? AND amount = 70",
                String.class, first.id())).containsOnlyNulls();
        assertThat(entryUsers("2026-01")).containsExactly(first.id());
        assertThat(count("SELECT points FROM monthly_leaderboard_entry WHERE rank = 1")).isEqualTo(500);
        assertTotalsMatchTheLedger(first);
        assertTotalsMatchTheLedger(newcomer);
        // An award of the running month is not affected.
        award(newcomer, 10, AFTER_JANUARY.plusSeconds(1));
        assertThat(count("SELECT points FROM user_monthly_points WHERE user_id = ? AND month = '2026-02'", newcomer.id())).isEqualTo(10);
    }

    // ---- races with the close (D-076 contract, BR-6.4) ----------------------------------------------

    private void waitForLockWaits(int atLeast) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < deadline) {
            if (count("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'") >= atLeast) {
                return;
            }
            Thread.onSpinWait();
        }
        throw new AssertionError("fewer than " + atLeast + " backends waited for a lock");
    }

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

    /** A transaction that reversed the award of {@code source} and is held open until {@code release} counts down. */
    private Future<Boolean> openReversal(ExecutorService pool, TestUser user, UUID source, CountDownLatch reversed,
            CountDownLatch release) {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        return pool.submit(() -> template.execute(status -> {
            ledger.reverseCheckIn(user.id(), source, AFTER_JANUARY);
            reversed.countDown();
            try {
                assertThat(release.await(60, TimeUnit.SECONDS)).isTrue();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return true;
        }));
    }

    @Test
    void aReversalThatCommitsBeforeTheCloseIsSeenByItAndTheWinnersAreRecomputed_BR6_4_BR11_2() throws Exception {
        // The first user is a probable winner, so the close waits for the reversal at the statistics lock; after the reversal the user
        // falls out of the top three, a user who was not locked becomes a winner and the close repeats instead of waiting for them.
        TestUser top = createSignedInUser();
        UUID topSource = award(top, 500, JANUARY);
        TestUser second = earner(400, JANUARY);
        TestUser third = earner(300, JANUARY);
        TestUser fourth = earner(200, JANUARY);
        TestUser fifth = earner(100, JANUARY);
        clock.set(AFTER_JANUARY);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch reversed = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            Future<Boolean> reversal = openReversal(pool, top, topSource, reversed, release);
            assertThat(reversed.await(30, TimeUnit.SECONDS)).isTrue();
            Future<List<String>> closing = pool.submit(() -> close.closeDueMonths());
            waitForLockWaits(1);

            release.countDown();
            assertThat(reversal.get(60, TimeUnit.SECONDS)).isTrue();
            assertThat(closing.get(60, TimeUnit.SECONDS)).containsExactly("2026-01");
        } finally {
            pool.shutdownNow();
        }

        // The reversal took the first user's 500 points to 0: they are not ranked; the close read the reduced value.
        assertThat(entryUsers("2026-01")).containsExactly(second.id(), third.id(), fourth.id(), fifth.id());
        assertThat(winnerBadges(second, "2026-01")).containsExactly("MONTHLY_CHAMPION");
        assertThat(winnerBadges(fourth, "2026-01")).containsExactly("MONTHLY_THIRD");
        assertThat(winnerBadges(top, "2026-01")).isEmpty();
        assertThat(count("SELECT count(*) FROM earned_badge WHERE month = '2026-01'")).isEqualTo(3);
        assertThat(count("SELECT points FROM user_monthly_points WHERE user_id = ? AND month = '2026-01'", top.id())).isZero();
        assertTotalsMatchTheLedger(top);
    }

    @Test
    void aReversalOfALowerRankedUserThatCommitsBeforeTheCloseIsWaitedForAtTheMonthRow_BR6_4_BR11_2() throws Exception {
        TestUser first = earner(500, JANUARY);
        TestUser second = earner(400, JANUARY);
        TestUser third = earner(300, JANUARY);
        TestUser low = createSignedInUser();
        UUID lowSource = award(low, 200, JANUARY);
        clock.set(AFTER_JANUARY);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch reversed = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            Future<Boolean> reversal = openReversal(pool, low, lowSource, reversed, release);
            assertThat(reversed.await(30, TimeUnit.SECONDS)).isTrue();
            Future<List<String>> closing = pool.submit(() -> close.closeDueMonths());
            waitForLockWaits(1);

            release.countDown();
            assertThat(reversal.get(60, TimeUnit.SECONDS)).isTrue();
            assertThat(closing.get(60, TimeUnit.SECONDS)).containsExactly("2026-01");
        } finally {
            pool.shutdownNow();
        }

        // Reversal first: the close waited and froze the reduced value (the user has 0 points and is not ranked).
        assertThat(entryUsers("2026-01")).containsExactly(first.id(), second.id(), third.id());
        assertThat(count("SELECT count(*) FROM monthly_leaderboard_entry WHERE user_id = ?", low.id())).isZero();
        assertTotalsMatchTheLedger(low);
    }

    @Test
    void aReversalThatArrivesWhileTheCloseHoldsTheMonthChangesTheTotalAndNeverTheClosedMonth_BR6_4_BR11_2() throws Exception {
        TestUser first = earner(500, JANUARY);
        earner(400, JANUARY);
        earner(300, JANUARY);
        TestUser low = createSignedInUser();
        UUID lowSource = award(low, 200, JANUARY);
        clock.set(AFTER_JANUARY);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try (Connection blocker = jdbc.getDataSource().getConnection()) {
            blocker.setAutoCommit(false);
            // An uncommitted winner badge of the first user: the close, which has already locked the month's rows by then, has to
            // wait for it at its own insert of the same badge. That holds the close halfway, with its marker and locks in place.
            try (PreparedStatement insert = blocker.prepareStatement("INSERT INTO earned_badge (id, user_id, badge_id, month, earned_at)"
                    + " SELECT ?, ?, id, '2026-01', now() FROM badge WHERE code = 'MONTHLY_CHAMPION'")) {
                insert.setObject(1, UUID.randomUUID());
                insert.setObject(2, first.id());
                insert.executeUpdate();
            }
            Future<List<String>> closing = pool.submit(() -> close.closeDueMonths());
            waitForLockWaits(1);
            // The reversal of the low user arrives now: the close's FOR SHARE lock on the month row makes it wait.
            CountDownLatch reversed = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            release.countDown();
            Future<Boolean> reversal = openReversal(pool, low, lowSource, reversed, release);
            waitForLockWaits(2);

            blocker.rollback();
            assertThat(closing.get(60, TimeUnit.SECONDS)).containsExactly("2026-01");
            assertThat(reversal.get(60, TimeUnit.SECONDS)).isTrue();
        } finally {
            pool.shutdownNow();
        }

        // Close first: the reversal saw the marker and left the month alone, but the total dropped (BR-6.4).
        assertThat(count("SELECT points FROM user_monthly_points WHERE user_id = ? AND month = '2026-01'", low.id())).isEqualTo(200);
        assertThat(count("SELECT points FROM monthly_leaderboard_entry WHERE user_id = ?", low.id())).isEqualTo(200);
        assertThat(count("SELECT total_points FROM user_stats WHERE user_id = ?", low.id())).isZero();
        assertThat(jdbc.queryForList("SELECT affects_month FROM point_transaction WHERE user_id = ? AND reason = 'REVERSAL'",
                String.class, low.id())).containsOnlyNulls().hasSize(1);
        assertTotalsMatchTheLedger(low);
        assertThat(count("SELECT count(*) FROM earned_badge WHERE month = '2026-01'")).isEqualTo(3);
    }

    @Test
    void theCloseWaitsForAnAwardInFlightAndRanksItsResult_BR11_2() throws Exception {
        TestUser first = earner(500, JANUARY);
        TestUser second = earner(400, JANUARY);
        TestUser third = earner(300, JANUARY);
        TestUser late = earner(100, JANUARY);
        clock.set(AFTER_JANUARY);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        try {
            CountDownLatch awarded = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            // An award stamped in January that has not committed yet (a check-in at 23:59:59 that is slow).
            Future<Boolean> award = pool.submit(() -> template.execute(status -> {
                ledger.award(late.id(), PointReason.CHECKIN_BASE, PointSourceType.CHECKIN, UUID.randomUUID().toString(), 350,
                        JANUARY.plusSeconds(10));
                awarded.countDown();
                try {
                    assertThat(release.await(60, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return true;
            }));
            assertThat(awarded.await(30, TimeUnit.SECONDS)).isTrue();
            Future<List<String>> closing = pool.submit(() -> close.closeDueMonths());
            waitForLockWaits(1);

            release.countDown();
            assertThat(award.get(60, TimeUnit.SECONDS)).isTrue();
            assertThat(closing.get(60, TimeUnit.SECONDS)).containsExactly("2026-01");
        } finally {
            pool.shutdownNow();
        }

        assertThat(entryUsers("2026-01")).containsExactly(first.id(), late.id(), second.id(), third.id());
        assertThat(count("SELECT points FROM monthly_leaderboard_entry WHERE user_id = ?", late.id())).isEqualTo(450);
        assertThat(winnerBadges(late, "2026-01")).containsExactly("MONTHLY_SECOND");
        assertThat(count("SELECT count(*) FROM earned_badge WHERE month = '2026-01'")).isEqualTo(3);
        assertTotalsMatchTheLedger(late);
    }

    @Test
    void theCloseWaitsForTheFirstAwardOfAUserWithoutAMonthRowAndRanksIt_BR11_2() throws Exception {
        TestUser first = earner(500, JANUARY);
        TestUser second = earner(400, JANUARY);
        TestUser newcomer = createSignedInUser();
        clock.set(AFTER_JANUARY);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        try {
            CountDownLatch awarded = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            // The user has no monthly row, so there is no row to lock: only the month gate keeps the close from missing this award.
            Future<Boolean> award = pool.submit(() -> template.execute(status -> {
                ledger.award(newcomer.id(), PointReason.CHECKIN_BASE, PointSourceType.CHECKIN, UUID.randomUUID().toString(), 450,
                        JANUARY.plusSeconds(10));
                awarded.countDown();
                try {
                    assertThat(release.await(60, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return true;
            }));
            assertThat(awarded.await(30, TimeUnit.SECONDS)).isTrue();
            Future<List<String>> closing = pool.submit(() -> close.closeDueMonths());
            waitForLockWaits(1);

            release.countDown();
            assertThat(award.get(60, TimeUnit.SECONDS)).isTrue();
            assertThat(closing.get(60, TimeUnit.SECONDS)).containsExactly("2026-01");
        } finally {
            pool.shutdownNow();
        }

        assertThat(entryUsers("2026-01")).containsExactly(first.id(), newcomer.id(), second.id());
        assertThat(count("SELECT points FROM user_monthly_points WHERE user_id = ? AND month = '2026-01'", newcomer.id()))
                .isEqualTo(450);
        assertThat(winnerBadges(newcomer, "2026-01")).containsExactly("MONTHLY_SECOND");
        assertTotalsMatchTheLedger(newcomer);
    }
}
