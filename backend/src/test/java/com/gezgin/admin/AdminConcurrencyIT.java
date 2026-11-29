package com.gezgin.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

/** BR-22: two administrators acting at the same moment never leave a half result, a duplicate or a missing audit row. */
class AdminConcurrencyIT extends AdminTestBase {

    private <T> List<T> together(int threads, Callable<T> task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    go.await();
                    return task.call();
                }));
            }
            go.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get());
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void twoAdministratorsResolvingOneReportAtOnceResolveItOnceAndAuditOnce_BR22() throws Exception {
        TestUser owner = createSignedInUser();
        UUID report = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO report (id, reporter_id, subject_user_id, target_type, target_id, reason, status, created_at)
                VALUES (?, ?, ?, 'USER', ?, 'SPAM', 'OPEN', now())""", report, createSignedInUser().id(), owner.id(), owner.id());
        String token = token(admin);

        List<GraphQlResponse> responses = together(4, () -> graphql(AdminModerationIT.RESOLVE,
                Map.of("i", Map.of("reportId", report.toString(), "status", "ACTIONED")), token));

        assertThat(responses.stream().filter(r -> r.errorCodeOrNull() == null)).hasSize(1);
        assertThat(responses.stream().filter(r -> "VALIDATION_FAILED".equals(r.errorCodeOrNull()))).hasSize(3);
        assertThat(audit("REPORT_RESOLVE")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM report WHERE id = ? AND status = 'ACTIONED' AND resolved_by = ?", report, admin.id()))
                .isEqualTo(1);
    }

    @Test
    void administratorsCreatingBadgesAtOnceGetDistinctCatalogPositions_BR22() throws Exception {
        String token = token(admin);
        int before = count("SELECT max(sort_order) FROM badge");
        int[] counter = {0};
        List<GraphQlResponse> responses = together(6, () -> {
            int n;
            synchronized (counter) {
                n = counter[0]++;
            }
            return graphql(AdminBadgesIT.CREATE, Map.of("input", AdminBadgesIT.badge("TEST_RACE_" + n, "ACHIEVEMENT",
                    "DISTINCT_PLACES", Map.of("n", 60 + n))), token);
        });

        assertThat(responses).allSatisfy(r -> assertThat(r.value("$.errors")).as(r.body()).isNull());
        assertThat(jdbc.queryForList("SELECT sort_order FROM badge WHERE code LIKE 'TEST\\_RACE\\_%' ORDER BY sort_order", Integer.class))
                .containsExactly(before + 1, before + 2, before + 3, before + 4, before + 5, before + 6);
        assertThat(audit("BADGE_CREATE")).isEqualTo(6);
    }

    @Test
    void twoAdministratorsCreatingTheSameBadgeCodeAtOnceCreateOneAndRefuseTheOther_BR22() throws Exception {
        String token = token(admin);
        List<GraphQlResponse> responses = together(3, () -> graphql(AdminBadgesIT.CREATE,
                Map.of("input", AdminBadgesIT.badge("TEST_RACE_SAME", "ACHIEVEMENT", "DISTINCT_PLACES", Map.of("n", 70))), token));

        assertThat(responses.stream().filter(r -> r.errorCodeOrNull() == null)).hasSize(1);
        assertThat(responses.stream().filter(r -> "VALIDATION_FAILED".equals(r.errorCodeOrNull()))).hasSize(2);
        assertThat(count("SELECT count(*) FROM badge WHERE code = 'TEST_RACE_SAME'")).isEqualTo(1);
        assertThat(audit("BADGE_CREATE")).isEqualTo(1);
    }

    @Test
    void aSuspensionAndACheckInOfTheSameUserAtOnceLeaveAConsistentAccount_BR22() throws Exception {
        TestUser user = createSignedInUser();
        UUID place = place();
        String adminToken = token(admin);
        List<Object> results = together(2, () -> {
            if (Thread.currentThread().getName().endsWith("1")) {
                return graphql(AdminUsersIT.SUSPEND, Map.of("id", user.id().toString()), adminToken);
            }
            return checkIn(user, place);
        });

        assertThat(results).hasSize(2);
        assertThat(count("SELECT count(*) FROM user_account WHERE id = ? AND suspended_at IS NOT NULL", user.id())).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM user_session WHERE user_id = ? AND revoked_at IS NULL", user.id())).isZero();
        int checkIns = count("SELECT count(*) FROM checkin WHERE user_id = ?", user.id());
        assertThat(count("SELECT checkin_count FROM user_stats WHERE user_id = ?", user.id())).isEqualTo(checkIns);
        assertThat(audit("USER_SUSPEND")).isEqualTo(1);
    }
}
