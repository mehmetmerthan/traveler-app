package com.gezgin.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.gamification.BadgeEngine;
import com.gezgin.support.GraphQlResponse;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** BR-16.11, DATA_MODEL section 9: deleting an account removes its earned badges (monthly ones too) and nothing of others. */
class BadgeErasureIT extends IdentityTestBase {

    @Autowired
    BadgeEngine engine;

    @Autowired
    PlatformTransactionManager transactionManager;

    private UUID badge(String code) {
        return jdbc.queryForObject("SELECT id FROM badge WHERE code = ?", UUID.class, code);
    }

    private void grant(UUID user, String code) {
        new TransactionTemplate(transactionManager).executeWithoutResult(
                s -> engine.grantReward(user, badge(code), null, Instant.now(), null));
    }

    @Test
    void deletingAnAccountRemovesItsEarnedBadgesOnly_BR16_11() {
        Session leaving = registerVerified("badge.leaving", "badge.leaving@example.com");
        Session staying = registerVerified("badge.staying", "badge.staying@example.com");
        grant(leaving.userId(), "ACH_FIRST_STEP");
        grant(leaving.userId(), "CITY_ISTANBUL");
        grant(staying.userId(), "ACH_FIRST_STEP");
        new TransactionTemplate(transactionManager).executeWithoutResult(
                s -> engine.grantMonthlyWinner(leaving.userId(), 1, "2026-10", Instant.now()));
        assertThat(count("SELECT count(*) FROM earned_badge WHERE user_id = ?", leaving.userId())).isEqualTo(3);

        GraphQlResponse response = deleteAccount(PASSWORD, leaving.accessToken());

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat(count("SELECT count(*) FROM earned_badge WHERE user_id = ?", leaving.userId())).isZero();
        assertThat(count("SELECT count(*) FROM earned_badge WHERE user_id = ?", staying.userId())).isEqualTo(1);
        assertThat(count("SELECT badge_count FROM user_stats WHERE user_id = ?", staying.userId())).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM badge", new Object[0])).isEqualTo(53);
    }

    @Test
    void aGrantRacingAnAccountDeletionNeitherDeadlocksNorLeavesRows_BR16_11() throws Exception {
        for (int round = 0; round < 6; round++) {
            Session leaving = registerVerified("badge.race" + round, "badge.race" + round + "@example.com");
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                CountDownLatch go = new CountDownLatch(1);
                Future<?> grant = pool.submit(() -> {
                    go.await();
                    grant(leaving.userId(), "ACH_FIRST_STEP");
                    return null;
                });
                Future<GraphQlResponse> deletion = pool.submit(() -> {
                    go.await();
                    return deleteAccount(PASSWORD, leaving.accessToken());
                });
                go.countDown();

                grant.get(60, TimeUnit.SECONDS);
                GraphQlResponse response = deletion.get(60, TimeUnit.SECONDS);
                assertThat(response.value("$.errors")).as(response.body()).isNull();
            } finally {
                pool.shutdownNow();
            }
            assertThat(count("SELECT count(*) FROM user_account WHERE id = ?", leaving.userId())).isZero();
            assertThat(count("SELECT count(*) FROM earned_badge WHERE user_id = ?", leaving.userId())).isZero();
        }
    }
}
