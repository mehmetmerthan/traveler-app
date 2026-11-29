package com.gezgin.gamification;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.checkin.PointReason;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The user lock of the ledger (BR-4.3, BR-22.3, BR-22.4) at the level of the ledger itself: without the lock these races
 * end in a failed transaction or in a wrong time, not in a duplicate row (the unique key alone would stop that).
 */
class PointLedgerConcurrencyIT extends com.gezgin.support.IntegrationTestBase {

    @Autowired
    PointLedger ledger;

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

    private long total(UUID userId) {
        return jdbc.queryForObject("SELECT total_points FROM user_stats WHERE user_id = ?", Long.class, userId);
    }

    private long ledgerSum(UUID userId) {
        return jdbc.queryForObject("SELECT COALESCE(sum(amount), 0) FROM point_transaction WHERE user_id = ?",
                Long.class, userId);
    }

    @Test
    void racingReEarnsAndReversalsOfOnePairNeverHoldTwoLiveAwardsOrFail_BR6_3() throws Exception {
        TestUser user = createSignedInUser();
        String place = UUID.randomUUID().toString();
        Instant at = clock.instant();
        assertThat(ledger.awardFirstVisit(user.id(), PointReason.FIRST_VISIT_PLACE, place, 15, at)).isEqualTo(15);
        ledger.reverseFirstVisit(user.id(), PointReason.FIRST_VISIT_PLACE, place, at);
        List<Callable<Integer>> calls = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            calls.add(() -> ledger.awardFirstVisit(user.id(), PointReason.FIRST_VISIT_PLACE, place, 15, at));
        }

        List<Integer> results = concurrently(calls);

        assertThat(results.stream().mapToInt(Integer::intValue).sum()).as("one re-earn").isEqualTo(15);
        assertThat(jdbc.queryForList("SELECT source_id FROM point_transaction WHERE user_id = ? AND reason ="
                + " 'FIRST_VISIT_PLACE' ORDER BY source_id", String.class, user.id()))
                .containsExactly("1:" + place, "2:" + place);
        assertThat(total(user.id())).isEqualTo(15).isEqualTo(ledgerSum(user.id()));
    }

    @Test
    void racingReversalsOfOneAwardReverseItOnceWithoutAFailure_BR6_3() throws Exception {
        TestUser user = createSignedInUser();
        String place = UUID.randomUUID().toString();
        Instant at = clock.instant();
        ledger.awardFirstVisit(user.id(), PointReason.FIRST_VISIT_PLACE, place, 15, at);
        List<Callable<Boolean>> calls = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            calls.add(() -> {
                ledger.reverseFirstVisit(user.id(), PointReason.FIRST_VISIT_PLACE, place, at);
                return true;
            });
        }

        concurrently(calls);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM point_transaction WHERE user_id = ? AND reason ="
                + " 'REVERSAL'", Integer.class, user.id())).isEqualTo(1);
        assertThat(total(user.id())).isZero();
    }

    @Test
    void anAwardThatQueuedBehindAnotherRequestNeverStampsAnEarlierTime_BR10_4() throws Exception {
        TestUser user = createSignedInUser();
        clock.set(Instant.parse("2026-01-15T10:00:00Z"));
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try (Connection holder = jdbc.getDataSource().getConnection()) {
            holder.setAutoCommit(false);
            // A check-in of the same user that holds the lock and has already stamped 10:45 (its own clock reading).
            try (PreparedStatement account = holder.prepareStatement(
                    "SELECT 1 FROM user_account WHERE id = ? FOR NO KEY UPDATE");
                    PreparedStatement stats = holder.prepareStatement("UPDATE user_stats SET total_points = 10,"
                            + " points_last_changed_at = '2026-01-15T10:45:00Z' WHERE user_id = ?")) {
                account.setObject(1, user.id());
                account.executeQuery().close();
                stats.setObject(1, user.id());
                stats.executeUpdate();
            }
            Future<Integer> job = pool.submit(() -> ledger.award(user.id(), PointReason.BADGE_STANDARD,
                    PointSourceType.EARNED_BADGE, UUID.randomUUID().toString(), 50));
            waitUntilALockWaitExists();
            clock.set(Instant.parse("2026-01-15T10:30:00Z"));
            holder.commit();

            assertThat(job.get(60, TimeUnit.SECONDS)).isEqualTo(50);
        } finally {
            pool.shutdownNow();
        }

        // The time is read after the lock (10:30, not the 10:00 of the request) and the tie-break time never moves back.
        assertThat(jdbc.queryForObject("SELECT created_at FROM point_transaction WHERE user_id = ?",
                java.sql.Timestamp.class, user.id()).toInstant()).isEqualTo(Instant.parse("2026-01-15T10:30:00Z"));
        assertThat(jdbc.queryForObject("SELECT points_last_changed_at FROM user_stats WHERE user_id = ?",
                java.sql.Timestamp.class, user.id()).toInstant()).isEqualTo(Instant.parse("2026-01-15T10:45:00Z"));
        assertThat(total(user.id())).isEqualTo(60);
    }

    private void waitUntilALockWaitExists() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < deadline) {
            if (jdbc.queryForObject("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'",
                    Integer.class) > 0) {
                return;
            }
            Thread.onSpinWait();
        }
        throw new AssertionError("the award never waited for the user lock");
    }
}
