package com.gezgin.testsupport;

import com.gezgin.checkin.CheckInCreated;
import com.gezgin.checkin.CheckInDeleted;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Holds one real check-in creation or deletion open inside its transaction, so a test can run another transaction (the monthly
 * close) against it in a chosen order without a hook in production code. The listeners are synchronous, so the pause happens
 * in the transaction of the request: before the Phase 5 listeners ({@link Phase#BEFORE_REWARDS}, the check-in row, the visit and
 * the counters are written, no point is) or after all of them ({@link Phase#AFTER_REWARDS}, every award or reversal is
 * written, nothing is committed). Registered only in the {@code probe} profile; one pause per arming, for one user.
 */
@Component
@Profile("probe")
public class CheckInTransactionGate {

    /** Where in the check-in transaction the request pauses. */
    public enum Phase {
        BEFORE_REWARDS,
        AFTER_REWARDS
    }

    /** A pause that is armed: the test waits on {@link #awaitPaused()}, then calls {@link #release()}. */
    public static final class Pause {
        private final UUID userId;
        private final Phase phase;
        private final CountDownLatch paused = new CountDownLatch(1);
        private final CountDownLatch released = new CountDownLatch(1);

        private Pause(UUID userId, Phase phase) {
            this.userId = userId;
            this.phase = phase;
        }

        /** Waits until the request of the user has reached the pause. */
        public void awaitPaused() throws InterruptedException {
            if (!paused.await(30, TimeUnit.SECONDS)) {
                throw new AssertionError("the request did not reach the pause");
            }
        }

        /** Lets the paused request go on (also safe before it paused: it then does not wait). */
        public void release() {
            released.countDown();
        }
    }

    private volatile Pause armed;

    /** Arms one pause for the next check-in creation or deletion of the user at the phase. */
    public Pause arm(UUID userId, Phase phase) {
        Pause pause = new Pause(userId, phase);
        armed = pause;
        return pause;
    }

    /** Disarms and releases whatever is armed; tests call this after each test. */
    public void reset() {
        Pause pause = armed;
        armed = null;
        if (pause != null) {
            pause.release();
        }
    }

    @EventListener
    @Order(Ordered.HIGHEST_PRECEDENCE)
    void createdFirst(CheckInCreated event) throws InterruptedException {
        pause(event.userId(), Phase.BEFORE_REWARDS);
    }

    @EventListener
    @Order(Ordered.LOWEST_PRECEDENCE)
    void createdLast(CheckInCreated event) throws InterruptedException {
        pause(event.userId(), Phase.AFTER_REWARDS);
    }

    @EventListener
    @Order(Ordered.HIGHEST_PRECEDENCE)
    void deletedFirst(CheckInDeleted event) throws InterruptedException {
        pause(event.userId(), Phase.BEFORE_REWARDS);
    }

    @EventListener
    @Order(Ordered.LOWEST_PRECEDENCE)
    void deletedLast(CheckInDeleted event) throws InterruptedException {
        pause(event.userId(), Phase.AFTER_REWARDS);
    }

    private void pause(UUID userId, Phase phase) throws InterruptedException {
        Pause pause = armed;
        if (pause == null || !pause.userId.equals(userId) || pause.phase != phase) {
            return;
        }
        armed = null;
        pause.paused.countDown();
        if (!pause.released.await(60, TimeUnit.SECONDS)) {
            throw new IllegalStateException("the paused request was never released");
        }
    }
}
