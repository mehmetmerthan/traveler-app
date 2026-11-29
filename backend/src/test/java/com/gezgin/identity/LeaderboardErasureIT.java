package com.gezgin.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.checkin.PointReason;
import com.gezgin.gamification.LeaderboardArchive;
import com.gezgin.gamification.MonthlyClose;
import com.gezgin.gamification.PointLedger;
import com.gezgin.gamification.PointSourceType;
import com.gezgin.support.GraphQlResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * BR-16.11, DATA_MODEL section 9: finalized monthly leaderboard rows stay with rank and points and lose the user reference when the
 * account is deleted; the live leaderboard data goes with the points eraser. The close and an account deletion never deadlock.
 */
class LeaderboardErasureIT extends IdentityTestBase {

    private static final Instant JANUARY = Instant.parse("2026-01-15T10:00:00Z");
    private static final Instant AFTER_JANUARY = Instant.parse("2026-01-31T21:10:00Z");

    @Autowired
    PointLedger ledger;

    @Autowired
    MonthlyClose close;

    @Autowired
    LeaderboardArchive archive;

    private void award(UUID user, int points) {
        ledger.award(user, PointReason.CHECKIN_BASE, PointSourceType.CHECKIN, UUID.randomUUID().toString(), points, JANUARY);
    }

    /** January is over for the whole test (the accounts and their tokens are made at this time); awards carry their own January time. */
    @BeforeEach
    void januaryIsOver() {
        clock.set(AFTER_JANUARY);
    }

    @Test
    void deletingAnAccountKeepsItsFinalizedEntriesWithRankAndPointsAndClearsTheReference_BR16_11() {
        Session leaving = registerVerified("lb.leaving", "lb.leaving@example.com");
        Session staying = registerVerified("lb.staying", "lb.staying@example.com");
        award(leaving.userId(), 500);
        award(staying.userId(), 300);
        close.closeDueMonths();
        assertThat(count("SELECT count(*) FROM monthly_leaderboard_entry WHERE user_id = ?", leaving.userId())).isEqualTo(1);

        GraphQlResponse response = deleteAccount(PASSWORD, leaving.accessToken());

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat(count("SELECT count(*) FROM user_account WHERE id = ?", leaving.userId())).isZero();
        assertThat(count("SELECT count(*) FROM monthly_leaderboard_entry")).isEqualTo(2);
        assertThat(jdbc.queryForList("SELECT rank || '/' || points || '/' || (user_id IS NULL) FROM monthly_leaderboard_entry"
                + " ORDER BY rank", String.class)).containsExactly("1/500/true", "2/300/false");
        assertThat(count("SELECT count(*) FROM monthly_close WHERE month = '2026-01'")).isEqualTo(1);
        // The live leaderboard data went with the points eraser; the winner badge of the deleted user with their badges.
        assertThat(count("SELECT count(*) FROM user_monthly_points WHERE user_id = ?", leaving.userId())).isZero();
        assertThat(count("SELECT count(*) FROM earned_badge WHERE user_id = ?", leaving.userId())).isZero();
        // The archive shows the row without any identity.
        var page = archive.ranking("2026-01", null, 0).orElseThrow();
        assertThat(page.entries().get(0).userId()).isNull();
        assertThat(page.entries().get(0).username()).isNull();
        assertThat(page.entries().get(0).points()).isEqualTo(500);
        assertThat(page.entries().get(1).username()).isEqualTo("lb.staying");
    }

    @Test
    void aCloseRacingAnAccountDeletionNeitherDeadlocksNorLeavesADanglingReference_BR16_11() throws Exception {
        for (int round = 0; round < 6; round++) {
            rateLimiter.clear();
            Session leaving = registerVerified("lb.race" + round, "lb.race" + round + "@example.com");
            Session other = registerVerified("lb.other" + round, "lb.other" + round + "@example.com");
            award(leaving.userId(), 500);
            award(other.userId(), 300);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                CountDownLatch go = new CountDownLatch(1);
                Future<List<String>> closing = pool.submit(() -> {
                    go.await();
                    return close.closeDueMonths();
                });
                Future<GraphQlResponse> deletion = pool.submit(() -> {
                    go.await();
                    return deleteAccount(PASSWORD, leaving.accessToken());
                });
                go.countDown();

                closing.get(60, TimeUnit.SECONDS);
                GraphQlResponse response = deletion.get(60, TimeUnit.SECONDS);
                assertThat(response.value("$.errors")).as(response.body()).isNull();
            } finally {
                pool.shutdownNow();
            }
            assertThat(count("SELECT count(*) FROM user_account WHERE id = ?", leaving.userId())).isZero();
            assertThat(count("SELECT count(*) FROM monthly_leaderboard_entry WHERE user_id = ?", leaving.userId())).isZero();
            assertThat(count("SELECT count(*) FROM monthly_leaderboard_entry WHERE user_id IS NOT NULL AND user_id NOT IN"
                    + " (SELECT id FROM user_account)")).as("no dangling reference").isZero();
            assertThat(count("SELECT count(*) FROM monthly_close WHERE month = '2026-01'")).isEqualTo(1);
            // Dense ranks whether the user was frozen (and then cleared) or deleted first.
            assertThat(jdbc.queryForList("SELECT rank FROM monthly_leaderboard_entry ORDER BY rank", Integer.class))
                    .isIn(List.of(1), List.of(1, 2));
            jdbc.update("DELETE FROM monthly_close");
            jdbc.update("DELETE FROM user_account");
        }
    }
}
