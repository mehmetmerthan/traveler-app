package com.gezgin.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.checkin.PointReason;
import com.gezgin.gamification.PointLedger;
import com.gezgin.gamification.PointSourceType;
import com.gezgin.support.GraphQlResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** BR-16.11, DATA_MODEL section 9: deleting an account removes its ledger and monthly points and nothing of others. */
class PointsErasureIT extends IdentityTestBase {

    @Autowired
    PointLedger ledger;

    @Test
    void deletingAnAccountRemovesItsPointTransactionsAndMonthlyPointsOnly_BR16_11() {
        Session leaving = registerVerified("points.leaving", "points.leaving@example.com");
        Session staying = registerVerified("points.staying", "points.staying@example.com");
        ledger.award(leaving.userId(), PointReason.BADGE_STANDARD, PointSourceType.EARNED_BADGE,
                UUID.randomUUID().toString(), 50);
        ledger.award(leaving.userId(), PointReason.CHALLENGE_COMPLETED, PointSourceType.USER_CHALLENGE,
                UUID.randomUUID().toString(), 70);
        ledger.award(staying.userId(), PointReason.BADGE_STANDARD, PointSourceType.EARNED_BADGE,
                UUID.randomUUID().toString(), 50);
        // A reversal row points at its award (self reference): both must go in one deletion.
        jdbc.update("""
                INSERT INTO point_transaction (id, user_id, amount, reason, source_type, source_id, month, reverses_id, created_at)
                SELECT gen_random_uuid(), user_id, -amount, 'REVERSAL', 'REVERSAL', id::text, month, id, now()
                  FROM point_transaction WHERE user_id = ? AND reason = 'BADGE_STANDARD'""", leaving.userId());

        GraphQlResponse response = deleteAccount(PASSWORD, leaving.accessToken());

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat(count("SELECT count(*) FROM point_transaction WHERE user_id = ?", leaving.userId())).isZero();
        assertThat(count("SELECT count(*) FROM user_monthly_points WHERE user_id = ?", leaving.userId())).isZero();
        assertThat(count("SELECT count(*) FROM point_transaction WHERE user_id = ?", staying.userId())).isEqualTo(1);
        assertThat(count("SELECT points FROM user_monthly_points WHERE user_id = ?", staying.userId())).isEqualTo(50);
        assertThat(count("SELECT total_points FROM user_stats WHERE user_id = ?", staying.userId())).isEqualTo(50);
    }

    @Test
    void aJobAwardRacingAnAccountDeletionNeitherDeadlocksNorLeavesRows_BR16_11() throws Exception {
        for (int round = 0; round < 6; round++) {
            Session leaving = registerVerified("points.race" + round, "points.race" + round + "@example.com");
            java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
            try {
                java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
                java.util.concurrent.Future<Integer> award = pool.submit(() -> {
                    go.await();
                    return ledger.award(leaving.userId(), PointReason.BADGE_STANDARD, PointSourceType.EARNED_BADGE,
                            UUID.randomUUID().toString(), 50);
                });
                java.util.concurrent.Future<GraphQlResponse> deletion = pool.submit(() -> {
                    go.await();
                    return deleteAccount(PASSWORD, leaving.accessToken());
                });
                go.countDown();

                assertThat(award.get(60, java.util.concurrent.TimeUnit.SECONDS)).isIn(0, 50);
                GraphQlResponse response = deletion.get(60, java.util.concurrent.TimeUnit.SECONDS);
                assertThat(response.value("$.errors")).as(response.body()).isNull();
            } finally {
                pool.shutdownNow();
            }
            assertThat(count("SELECT count(*) FROM user_account WHERE id = ?", leaving.userId())).isZero();
            assertThat(count("SELECT count(*) FROM point_transaction WHERE user_id = ?", leaving.userId())).isZero();
            assertThat(count("SELECT count(*) FROM user_monthly_points WHERE user_id = ?", leaving.userId())).isZero();
        }
    }
}
