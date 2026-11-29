package com.gezgin.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.gamification.ChallengeInstanceService;
import com.gezgin.support.GraphQlResponse;
import com.gezgin.testsupport.CheckInTransactionGate;
import com.gezgin.testsupport.CheckInTransactionGate.Pause;
import com.gezgin.testsupport.CheckInTransactionGate.Phase;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * BR-22: admin writes against the transactions they can meet, with the interleaving forced and no sleep. A real check-in is held
 * open inside its transaction by {@link CheckInTransactionGate}, or a test transaction holds the row an account deletion or another
 * writer would hold; the test waits (bounded) until the admin request is really blocked on a lock, then lets the other side go.
 * Every wait is bounded, so a deadlock fails the test instead of hanging it, and the final state is checked each time.
 */
class AdminRaceIT extends AdminTestBase {

    private static final long LIMIT_SECONDS = 30;

    @Autowired
    CheckInTransactionGate gate;

    @Autowired
    TransactionTemplate transaction;

    @Autowired
    ChallengeInstanceService instances;

    private ExecutorService pool;

    @BeforeEach
    void openPool() {
        gate.reset();
        pool = Executors.newFixedThreadPool(5);
    }

    @AfterEach
    void closePool() {
        gate.reset();
        pool.shutdownNow();
    }

    // ---- helpers ------------------------------------------------------------------------------------

    /** A transaction of the test that holds what {@code lock} took until {@link #finish}, which first runs {@code last}. */
    private final class Held {
        private final CountDownLatch ready = new CountDownLatch(1);
        private final CountDownLatch go = new CountDownLatch(1);
        private final Future<?> done;

        Held(Consumer<JdbcTemplate> lock, Consumer<JdbcTemplate> last) {
            done = pool.submit(() -> transaction.executeWithoutResult(status -> {
                lock.accept(jdbc);
                ready.countDown();
                try {
                    if (!go.await(LIMIT_SECONDS, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("never released");
                    }
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
                last.accept(jdbc);
            }));
            try {
                assertThat(ready.await(LIMIT_SECONDS, TimeUnit.SECONDS)).as("the test transaction holds its locks").isTrue();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }

        void finish() throws Exception {
            go.countDown();
            done.get(LIMIT_SECONDS, TimeUnit.SECONDS);
        }
    }

    /** Spins on a query (no sleep) until at least {@code sessions} backends wait for a lock; fails after the limit. */
    private void awaitBlocked(int sessions) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(LIMIT_SECONDS);
        while (System.nanoTime() < deadline) {
            Integer blocked = jdbc.queryForObject(
                    "SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock' AND datname = current_database()",
                    Integer.class);
            if (blocked != null && blocked >= sessions) {
                return;
            }
            Thread.onSpinWait();
        }
        throw new AssertionError("fewer than " + sessions + " requests are waiting for a lock");
    }

    private static <T> T get(Future<T> future) throws Exception {
        return future.get(LIMIT_SECONDS, TimeUnit.SECONDS);
    }

    private UUID createBadge(String code) {
        return UUID.fromString(adminOk(AdminBadgesIT.CREATE, Map.of("input",
                AdminBadgesIT.badge(code, "ACHIEVEMENT", "DISTINCT_PLACES", Map.of("n", 1)))).path("$.data.adminCreateBadge.id"));
    }

    private GraphQlResponse deactivate(UUID badge) {
        return admin(AdminBadgesIT.UPDATE, Map.of("input", Map.of("id", badge.toString(), "active", false)));
    }

    /** The counter equals the active collection badges the user holds: the invariant of BadgeAdmin.update and BadgeEngine.earn. */
    private void assertCounterMatchesTheCollection(TestUser user) {
        int held = count("SELECT count(*) FROM earned_badge e JOIN badge b ON b.id = e.badge_id"
                + " WHERE e.user_id = ? AND e.month IS NULL AND b.active AND b.in_collection", user.id());
        assertThat(count("SELECT badge_count FROM user_stats WHERE user_id = ?", user.id())).isEqualTo(held);
    }

    // ---- the holder counters against an in-flight check-in (both orders) ------------------------------------

    @Test
    void aBadgeDeactivatedWhileACheckInHoldsAnUncommittedEarnWaitsForItAndCountsIt_BR22() throws Exception {
        UUID badge = createBadge("TEST_RACE_A");
        TestUser user = createSignedInUser();
        UUID place = place();
        Pause pause = gate.arm(user.id(), Phase.AFTER_REWARDS);
        Future<GraphQlResponse> checkIn = pool.submit(() -> checkIn(user, place));
        pause.awaitPaused();

        Future<GraphQlResponse> deactivation = pool.submit(() -> deactivate(badge));
        awaitBlocked(1);
        assertThat(deactivation.isDone()).as("the update waits for the transaction that earned the badge").isFalse();
        pause.release();

        assertThat(get(checkIn).value("$.errors")).isNull();
        assertThat(get(deactivation).value("$.errors")).isNull();
        assertThat(count("SELECT count(*) FROM earned_badge WHERE user_id = ? AND badge_id = ?", user.id(), badge))
                .as("earned badges are never revoked").isEqualTo(1);
        assertThat(count("SELECT count(*) FROM badge WHERE id = ? AND NOT active", badge)).isEqualTo(1);
        assertCounterMatchesTheCollection(user);
    }

    @Test
    void aBadgeDeactivatedBeforeAHeldCheckInEvaluatesIsNotEarnedAndTheCounterIsRight_BR22() throws Exception {
        UUID badge = createBadge("TEST_RACE_B");
        TestUser user = createSignedInUser();
        UUID place = place();
        Pause pause = gate.arm(user.id(), Phase.BEFORE_REWARDS);
        Future<GraphQlResponse> checkIn = pool.submit(() -> checkIn(user, place));
        pause.awaitPaused();

        assertThat(deactivate(badge).value("$.errors")).isNull();
        pause.release();

        assertThat(get(checkIn).value("$.errors")).isNull();
        assertThat(count("SELECT count(*) FROM earned_badge WHERE user_id = ? AND badge_id = ?", user.id(), badge)).isZero();
        assertCounterMatchesTheCollection(user);
    }

    @Test
    void aCheckInThatReadTheBadgeBeforeItWasSwitchedOffDoesNotEarnItAfterTheCommit_BR22() throws Exception {
        UUID badge = createBadge("TEST_RACE_C");
        TestUser user = createSignedInUser();
        UUID place = place();
        // The test plays the administrator: it holds the badge row with the deactivation uncommitted, so the check-in still reads the
        // badge as active, records the earned row and then has to wait for the share lock on the badge row.
        Held administrator = new Held(template -> {
            template.queryForObject("SELECT id FROM badge WHERE id = ? FOR NO KEY UPDATE", UUID.class, badge);
            template.update("UPDATE badge SET active = FALSE WHERE id = ?", badge);
        }, template -> { });
        Future<GraphQlResponse> checkIn = pool.submit(() -> checkIn(user, place));
        awaitBlocked(1);
        assertThat(checkIn.isDone()).isFalse();
        administrator.finish();

        assertThat(get(checkIn).value("$.errors")).isNull();
        assertThat(count("SELECT count(*) FROM earned_badge WHERE user_id = ? AND badge_id = ?", user.id(), badge))
                .as("the earned row recorded before the wait was taken back").isZero();
        assertThat(count("SELECT count(*) FROM checkin WHERE user_id = ?", user.id())).isEqualTo(1);
        assertCounterMatchesTheCollection(user);
    }

    // ---- the holder counters against an account deletion ------------------------------------------------------

    @Test
    void theHolderUpdateAndAnAccountDeletionOfAHolderBothFinishWithoutADeadlock_BR22() throws Exception {
        Real holder = real("race_holder");
        TestUser other = createSignedInUser();
        UUID badge = createBadge("TEST_RACE_E");
        checkInOk(holder.user(), place());
        checkInOk(other, place());
        assertThat(count("SELECT count(*) FROM earned_badge WHERE badge_id = ?", badge)).isEqualTo(2);
        int before = count("SELECT badge_count FROM user_stats WHERE user_id = ?", other.id());

        // Someone holds the holder's statistics row, as the middle of a deletion would: both requests queue behind it.
        Held middle = new Held(template -> template.queryForObject(
                "SELECT user_id FROM user_stats WHERE user_id = ? FOR UPDATE", UUID.class, holder.user().id()), template -> { });
        Future<GraphQlResponse> deactivation = pool.submit(() -> deactivate(badge));
        Future<GraphQlResponse> deletion = pool.submit(() -> graphql(
                "mutation($i: DeleteAccountInput!) { deleteAccount(input: $i) { success } }",
                Map.of("i", Map.of("password", PASSWORD)), holder.user().accessToken()));
        awaitBlocked(2);
        middle.finish();

        assertThat(get(deactivation).value("$.errors")).isNull();
        assertThat(get(deletion).value("$.errors")).isNull();
        assertThat(count("SELECT count(*) FROM user_account WHERE id = ?", holder.user().id())).isZero();
        assertThat(count("SELECT count(*) FROM badge WHERE id = ? AND NOT active", badge)).isEqualTo(1);
        assertThat(count("SELECT badge_count FROM user_stats WHERE user_id = ?", other.id())).isEqualTo(before - 1);
        assertCounterMatchesTheCollection(other);
    }

    // ---- suspension against an in-flight check-in ---------------------------------------------------------------

    @Test
    void aSuspensionWaitsForTheCheckInThatIsInFlightAndLeavesAConsistentAccount_BR22() throws Exception {
        TestUser user = createSignedInUser();
        UUID place = place();
        Pause pause = gate.arm(user.id(), Phase.AFTER_REWARDS);
        Future<GraphQlResponse> checkIn = pool.submit(() -> checkIn(user, place));
        pause.awaitPaused();

        Future<GraphQlResponse> suspension = pool.submit(() -> admin(AdminUsersIT.SUSPEND, Map.of("id", user.id().toString())));
        awaitBlocked(1);
        assertThat(suspension.isDone()).as("the suspension waits for the account lock the check-in holds").isFalse();
        pause.release();

        assertThat(get(checkIn).value("$.errors")).isNull();
        assertThat(get(suspension).value("$.errors")).isNull();
        assertThat(count("SELECT count(*) FROM user_account WHERE id = ? AND suspended_at IS NOT NULL", user.id())).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM user_session WHERE user_id = ? AND revoked_at IS NULL", user.id())).isZero();
        assertThat(count("SELECT checkin_count FROM user_stats WHERE user_id = ?", user.id()))
                .isEqualTo(count("SELECT count(*) FROM checkin WHERE user_id = ? AND deleted_at IS NULL", user.id())).isEqualTo(1);
        assertThat(points(user)).isPositive();
        assertThat(audit("USER_SUSPEND")).isEqualTo(1);
    }

    @Test
    void unsuspendingRevokesASessionThatWasCreatedDuringTheSuspension_BR12_10() {
        TestUser user = createSignedInUser();
        adminOk(AdminUsersIT.SUSPEND, Map.of("id", user.id().toString()));
        // A session that appeared while the account was suspended (for example from a request that started before it).
        jdbc.update("""
                INSERT INTO user_session (id, user_id, family_id, refresh_token_hash, created_at, last_used_at, expires_at)
                VALUES (?, ?, ?, ?, now(), now(), now() + interval '30 days')""", UUID.randomUUID(), user.id(), UUID.randomUUID(),
                UUID.randomUUID().toString().replace("-", ""));
        assertThat(count("SELECT count(*) FROM user_session WHERE user_id = ? AND revoked_at IS NULL", user.id())).isEqualTo(1);

        adminOk(AdminUsersIT.UNSUSPEND, Map.of("id", user.id().toString()));

        assertThat(count("SELECT count(*) FROM user_session WHERE user_id = ? AND revoked_at IS NULL", user.id())).isZero();
    }

    @Test
    void unsuspendingAnAccountThatIsNotSuspendedKeepsItsSessionsAndPushTokensButIsStillAudited_BR12_10() {
        TestUser user = createSignedInUser();
        assertThat(graphql("mutation($i: RegisterPushTokenInput!) { registerPushToken(input: $i) { success } }",
                Map.of("i", Map.of("token", "ExponentPushToken[keepme]", "platform", "IOS")), token(user)).value("$.errors")).isNull();

        adminOk(AdminUsersIT.UNSUSPEND, Map.of("id", user.id().toString()));

        assertThat(count("SELECT count(*) FROM user_session WHERE user_id = ? AND revoked_at IS NULL", user.id())).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM push_token WHERE user_id = ?", user.id())).isEqualTo(1);
        assertThat(audit("USER_UNSUSPEND")).isEqualTo(1);
    }

    @Test
    void everyAdminBadgeWriteWaitsForTheCatalogLockSoOnlyOneRunsAtATime_BR22() throws Exception {
        UUID badge = createBadge("TEST_RACE_SERIAL");
        Held writer = new Held(template -> template.queryForObject("SELECT pg_advisory_xact_lock(hashtext('gezgin-badge-catalog-order'))",
                Object.class), template -> { });
        Future<GraphQlResponse> update = pool.submit(() -> admin(AdminBadgesIT.UPDATE,
                Map.of("input", Map.of("id", badge.toString(), "nameEn", "Serialized"))));
        awaitBlocked(1);
        assertThat(update.isDone()).as("a badge update waits for the other badge writer").isFalse();
        writer.finish();

        assertThat(get(update).value("$.errors")).isNull();
        assertThat(count("SELECT count(*) FROM badge WHERE id = ? AND name_en = 'Serialized'", badge)).isEqualTo(1);
    }

    // ---- content removal against the owner's account deletion ---------------------------------------------------

    @Test
    void removingContentWhileTheOwnerIsBeingDeletedAnswersNotFoundAndLeavesNothing_BR22() throws Exception {
        TestUser owner = createSignedInUser();
        UUID checkIn = checkInOk(owner, place());
        Held deletion = new Held(template -> template.queryForObject("SELECT id FROM user_account WHERE id = ? FOR UPDATE", UUID.class,
                owner.id()), template -> template.update("DELETE FROM user_account WHERE id = ?", owner.id()));
        Future<GraphQlResponse> removal = pool.submit(() -> admin(AdminModerationIT.REMOVE, Map.of("i", Map.of("targetType", "CHECKIN",
                "targetId", checkIn.toString(), "reason", "SPAM"))));
        awaitBlocked(1);
        assertThat(removal.isDone()).isFalse();
        deletion.finish();

        assertThat(get(removal).errorCode()).isEqualTo("NOT_FOUND");
        assertThat(audit("CONTENT_REMOVE")).isZero();
        assertThat(count("SELECT count(*) FROM checkin WHERE id = ?", checkIn)).isZero();
    }

    // ---- a one-off instance against the generation -------------------------------------------------------------

    @Test
    void creatingAOneOffInstanceWhileTheGenerationRunsLeavesOneInstanceOfEachKind_D082() throws Exception {
        String templateId = adminOk(AdminChallengesIT.CREATE, Map.of("input", AdminChallengesIT.template("TEST_RACE_GEN",
                "TOTAL_CHECKINS", 1, Map.of()))).path("$.data.adminCreateChallengeTemplate.id");
        // A month later the template has no instance for the new month, so the generation has something to insert.
        clock.advance(Duration.ofDays(40));
        String month = java.time.YearMonth.from(clock.instant().atZone(java.time.ZoneId.of("Europe/Istanbul"))).toString();
        Held template = new Held(jdbcTemplate -> jdbcTemplate.queryForObject(
                "SELECT id FROM challenge_template WHERE id = ?::uuid FOR UPDATE", UUID.class, templateId), jdbcTemplate -> { });
        Future<GraphQlResponse> oneOff = pool.submit(() -> admin(AdminChallengesIT.CREATE_INSTANCE, Map.of("input", Map.of(
                "templateId", templateId, "startsAt", clock.instant().minus(Duration.ofDays(1)).toString(),
                "endsAt", clock.instant().plus(Duration.ofDays(5)).toString()))));
        Future<Integer> generation = pool.submit(() -> instances.ensureInstances());
        awaitBlocked(2);
        template.finish();

        assertThat(get(oneOff).value("$.errors")).isNull();
        assertThat(get(generation)).isPositive();
        assertThat(count("SELECT count(*) FROM challenge WHERE template_id = ?::uuid AND period_key = ?", templateId, month)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM challenge WHERE template_id = ?::uuid AND period_key IS NULL", templateId)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM challenge WHERE template_id = ?::uuid", templateId)).isEqualTo(3);
    }
}
