package com.gezgin.checkin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.gamification.MonthlyClose;
import com.gezgin.support.GraphQlResponse;
import com.gezgin.testsupport.CheckInTransactionGate;
import com.gezgin.testsupport.CheckInTransactionGate.Phase;
import com.gezgin.testsupport.CheckInTransactionGate.Pause;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * A real check-in creation or deletion against the monthly close of the month it belongs to, in both orders (P5-05 review
 * MINOR-3(b); BR-6.4, BR-11.2, D-076, DATA_MODEL section 10 "Leaderboards and the monthly close").
 *
 * <p>The clock stands at the month edge: the check-in or deletion starts at 23:59:59 on 31 January (app time zone), so every
 * award and reversal belongs to January, then the clock moves past the end of the month and the grace period, and the close is
 * due. The request is held open inside its transaction by {@link CheckInTransactionGate} (latches, no sleeps, nothing added to
 * production code):
 * <ul>
 *   <li>held <b>after</b> the awards or reversals (written, not committed): the close must wait for it and then rank its result;
 *   <li>held <b>before</b> them (the check-in row and the counters written): the close finishes first and the award or reversal
 *       that follows is late: it changes the total and the ledger but no monthly row, no frozen rank and no winner badge.
 * </ul>
 * Both sides must finish within a timeout (no deadlock), and the monthly row must equal the sum of the ledger rows that affect
 * the month. In the "close first" tests the user is not among the three probable winners, so the close does not need the user's
 * statistics row, which the held request owns: the order is then decided by the gate, not by a lock the close takes first.
 */
class CheckInMonthlyCloseRaceIT extends CheckInTestBase {

    private static final Instant EARLY = Instant.parse("2026-01-15T10:00:00Z");
    /** 23:59:59 on 31 January in Istanbul (UTC+3). */
    private static final Instant EDGE = Instant.parse("2026-01-31T20:59:59Z");
    /** Ten minutes after midnight in Istanbul: January is over and the five-minute grace period has passed. */
    private static final Instant DUE = Instant.parse("2026-01-31T21:10:00Z");
    private static final String JANUARY = "2026-01";
    private static final long TIMEOUT_SECONDS = 60;

    @Autowired
    MonthlyClose close;

    @Autowired
    CheckInTransactionGate gate;

    private ExecutorService pool;

    @BeforeEach
    void startPool() {
        gate.reset();
        pool = Executors.newFixedThreadPool(2);
    }

    @AfterEach
    void stopPool() {
        gate.reset();
        pool.shutdownNow();
    }

    // ---- helpers -------------------------------------------------------------------------------

    /** A user whose January points are arranged directly, as LeaderboardTestBase does: they only fill the ranking. */
    private TestUser rival(int points) {
        TestUser user = createSignedInUser();
        jdbc.update("INSERT INTO user_monthly_points (user_id, month, points, last_changed_at) VALUES (?, ?, ?, ?)", user.id(),
                JANUARY, points, Timestamp.from(EARLY));
        jdbc.update("UPDATE user_stats SET total_points = ?, points_last_changed_at = ? WHERE user_id = ?", points,
                Timestamp.from(EARLY), user.id());
        return user;
    }

    private Integer januaryPoints(TestUser user) {
        List<Integer> rows = jdbc.queryForList("SELECT points FROM user_monthly_points WHERE user_id = ? AND month = ?",
                Integer.class, user.id(), JANUARY);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private long total(TestUser user) {
        return jdbc.queryForObject("SELECT total_points FROM user_stats WHERE user_id = ?", Long.class, user.id());
    }

    private long ledgerSum(TestUser user) {
        return jdbc.queryForObject("SELECT COALESCE(sum(amount), 0) FROM point_transaction WHERE user_id = ?", Long.class,
                user.id());
    }

    /** The invariant of BR-6.4 and BR-22: monthly rows are exactly the sum of the ledger rows that affect the month, the total is the whole ledger. */
    private void assertTotalsMatchTheLedger(TestUser user) {
        assertThat(jdbc.queryForList("SELECT month || '=' || points FROM user_monthly_points WHERE user_id = ? ORDER BY month",
                String.class, user.id())).containsExactlyElementsOf(jdbc.queryForList(
                        "SELECT affects_month || '=' || sum(amount) FROM point_transaction WHERE user_id = ? AND"
                                + " affects_month IS NOT NULL GROUP BY affects_month ORDER BY affects_month",
                        String.class, user.id()));
        assertThat(total(user)).as("total points").isEqualTo(ledgerSum(user));
    }

    private Map<String, Object> frozen(TestUser user) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT rank, points FROM monthly_leaderboard_entry WHERE month = ? AND user_id = ?", JANUARY, user.id());
        return rows.isEmpty() ? null : rows.get(0);
    }

    private List<String> winnerBadges(TestUser user) {
        return jdbc.queryForList("SELECT b.code FROM earned_badge e JOIN badge b ON b.id = e.badge_id"
                + " WHERE e.user_id = ? AND e.month = ? ORDER BY b.code", String.class, user.id(), JANUARY);
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private void waitForLockWait() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < deadline) {
            if (count("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'") >= 1) {
                return;
            }
            Thread.onSpinWait();
        }
        throw new AssertionError("no backend waited for a lock");
    }

    private static void assertNoErrors(GraphQlResponse response) {
        assertThat(response.value("$.errors")).as(response.body()).isNull();
    }

    // ---- creation: the award is in flight when the close starts --------------------------------

    @Test
    void aCheckInThatIsAwardedBeforeTheCloseFreezesIsRankedByIt_BR11_2_D076() throws Exception {
        TestUser rival = rival(100);
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        clock.set(EDGE);
        Pause pause = gate.arm(user.id(), Phase.AFTER_REWARDS);
        Future<GraphQlResponse> creating = pool.submit(() -> create(user, input(place)));
        pause.awaitPaused();
        clock.set(DUE);
        Future<Boolean> closing = pool.submit(() -> close.closeMonth(JANUARY));
        waitForLockWait();
        assertThat(closing.isDone()).as("the close waits for the award in flight").isFalse();

        pause.release();
        GraphQlResponse response = creating.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertThat(closing.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        assertNoErrors(response);
        assertThat((Integer) response.path("$.data.createCheckIn.points.total")).isPositive();
        assertThat(januaryPoints(user)).as("the award is in the month").isPositive();
        assertThat(januaryPoints(user)).isEqualTo((int) ledgerSum(user));
        assertTotalsMatchTheLedger(user);
        // The close read the award: it is in the frozen ranking at the value of the monthly row, and the winners are right.
        assertThat(frozen(user)).containsEntry("rank", 1).containsEntry("points", januaryPoints(user));
        assertThat(frozen(rival)).containsEntry("rank", 2).containsEntry("points", 100);
        assertThat(winnerBadges(user)).containsExactly("MONTHLY_CHAMPION");
        assertThat(winnerBadges(rival)).containsExactly("MONTHLY_SECOND");
        assertThat(count("SELECT count(*) FROM monthly_close WHERE month = ?", JANUARY)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM point_transaction WHERE user_id = ? AND affects_month IS NULL", user.id())).isZero();
    }

    @Test
    void aCheckInThatIsAwardedAfterTheCloseIsLateAndChangesNoMonthRankOrWinner_BR6_4_BR11_2_D076() throws Exception {
        TestUser rival = rival(100);
        TestUser user = createSignedInUser();
        UUID place = placeIstanbul();
        clock.set(EDGE);
        Pause pause = gate.arm(user.id(), Phase.BEFORE_REWARDS);
        Future<GraphQlResponse> creating = pool.submit(() -> create(user, input(place)));
        pause.awaitPaused();
        clock.set(DUE);
        // The check-in holds its own statistics row, not the ranking's: the close finishes while the request is held.
        Future<Boolean> closing = pool.submit(() -> close.closeMonth(JANUARY));
        assertThat(closing.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(creating.isDone()).as("the check-in is still held").isFalse();

        pause.release();
        GraphQlResponse response = creating.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

        assertNoErrors(response);
        assertThat((Integer) response.path("$.data.createCheckIn.points.total")).as("the user earned the points").isPositive();
        assertThat(total(user)).as("the late award is in the total").isEqualTo(ledgerSum(user)).isPositive();
        assertThat(januaryPoints(user)).as("no monthly row").isNull();
        assertTotalsMatchTheLedger(user);
        assertThat(count("SELECT count(*) FROM point_transaction WHERE user_id = ? AND affects_month IS NOT NULL", user.id()))
                .isZero();
        assertThat(count("SELECT count(*) FROM point_transaction WHERE user_id = ? AND month = ?", user.id(), JANUARY))
                .as("the rows still say they were made in January").isPositive();
        assertThat(frozen(user)).as("no frozen rank").isNull();
        assertThat(frozen(rival)).containsEntry("rank", 1).containsEntry("points", 100);
        assertThat(winnerBadges(user)).isEmpty();
        assertThat(winnerBadges(rival)).containsExactly("MONTHLY_CHAMPION");
        assertThat(count("SELECT count(*) FROM monthly_leaderboard_entry WHERE month = ?", JANUARY)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM earned_badge WHERE month = ?", JANUARY)).isEqualTo(1);
    }

    // ---- deletion: the reversal is in flight when the close starts -----------------------------

    /** Two January check-ins of the user (so points remain after one is deleted); returns the id of the second. */
    private UUID twoCheckIns(TestUser user) {
        UUID first = placeIstanbul();
        UUID second = placeNorth();
        clock.set(EARLY);
        createOk(user, first);
        clock.set(EDGE.minusSeconds(30));
        return createOk(user, second);
    }

    @Test
    void aDeletionThatReversesBeforeTheCloseFreezesIsSeenByIt_BR6_4_D076() throws Exception {
        TestUser rival = rival(100);
        TestUser user = createSignedInUser();
        UUID doomed = twoCheckIns(user);
        int before = januaryPoints(user);
        clock.set(EDGE);
        Pause pause = gate.arm(user.id(), Phase.AFTER_REWARDS);
        Future<GraphQlResponse> deleting = pool.submit(() -> delete(user, doomed));
        pause.awaitPaused();
        clock.set(DUE);
        // The user is one of the probable winners, so the close waits for their statistics row, which the deletion holds.
        Future<Boolean> closing = pool.submit(() -> close.closeMonth(JANUARY));
        waitForLockWait();
        assertThat(closing.isDone()).as("the close waits for the reversal in flight").isFalse();

        pause.release();
        GraphQlResponse response = deleting.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertThat(closing.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        assertNoErrors(response);
        assertThat(januaryPoints(user)).as("the reversal reduced the month before the freeze").isLessThan(before).isPositive();
        assertThat(januaryPoints(user)).isEqualTo((int) ledgerSum(user));
        assertTotalsMatchTheLedger(user);
        assertThat(count("SELECT count(*) FROM point_transaction WHERE user_id = ? AND reason = 'REVERSAL' AND affects_month = ?",
                user.id(), JANUARY)).isEqualTo(2);
        // The close read the reduced value.
        assertThat(frozen(user)).containsEntry("rank", 1).containsEntry("points", januaryPoints(user));
        assertThat(frozen(rival)).containsEntry("rank", 2).containsEntry("points", 100);
        assertThat(winnerBadges(user)).containsExactly("MONTHLY_CHAMPION");
        assertThat(winnerBadges(rival)).containsExactly("MONTHLY_SECOND");
    }

    @Test
    void aDeletionThatReversesAfterTheCloseChangesTheTotalAndNeverTheClosedMonth_BR6_4_D076() throws Exception {
        TestUser first = rival(300000);
        TestUser second = rival(200000);
        TestUser third = rival(100000);
        TestUser user = createSignedInUser();
        UUID doomed = twoCheckIns(user);
        int before = januaryPoints(user);
        long totalBefore = total(user);
        clock.set(EDGE);
        Pause pause = gate.arm(user.id(), Phase.BEFORE_REWARDS);
        Future<GraphQlResponse> deleting = pool.submit(() -> delete(user, doomed));
        pause.awaitPaused();
        clock.set(DUE);
        // The user is fourth, so the close needs neither their statistics row nor a lock the held deletion owns: it finishes first.
        Future<Boolean> closing = pool.submit(() -> close.closeMonth(JANUARY));
        assertThat(closing.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(deleting.isDone()).as("the deletion is still held").isFalse();

        pause.release();
        GraphQlResponse response = deleting.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

        assertNoErrors(response);
        assertThat(total(user)).as("the reversal lowered the total").isLessThan(totalBefore);
        assertThat(januaryPoints(user)).as("the closed month is untouched").isEqualTo(before);
        assertTotalsMatchTheLedger(user);
        assertThat(count("SELECT count(*) FROM point_transaction WHERE user_id = ? AND reason = 'REVERSAL' AND affects_month IS NULL",
                user.id())).as("the reversals did not touch the month").isEqualTo(2);
        assertThat(count("SELECT count(*) FROM point_transaction WHERE user_id = ? AND reason = 'REVERSAL' AND affects_month IS NOT NULL",
                user.id())).isZero();
        assertThat(frozen(user)).containsEntry("rank", 4).containsEntry("points", before);
        assertThat(winnerBadges(user)).isEmpty();
        assertThat(winnerBadges(first)).containsExactly("MONTHLY_CHAMPION");
        assertThat(winnerBadges(second)).containsExactly("MONTHLY_SECOND");
        assertThat(winnerBadges(third)).containsExactly("MONTHLY_THIRD");
        assertThat(count("SELECT count(*) FROM earned_badge WHERE month = ?", JANUARY)).isEqualTo(3);
    }
}
