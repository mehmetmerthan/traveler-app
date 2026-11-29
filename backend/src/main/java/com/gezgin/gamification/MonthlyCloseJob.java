package com.gezgin.gamification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs the monthly close (BR-11.1) once at startup, so a month that ended during a downtime is finalized at once (catch-up), and
 * then every {@code gezgin.leaderboard.close-interval} (ten minutes by default, so a month is closed shortly after its end plus
 * the grace period of {@link MonthlyClose}). The work, {@link MonthlyClose#closeDueMonths()}, is idempotent and safe on several
 * instances at once (BR-11.3, BR-22.5), so overlapping runs are harmless.
 */
@Component
class MonthlyCloseJob {

    private static final Logger LOG = LoggerFactory.getLogger(MonthlyCloseJob.class);

    private final MonthlyClose close;

    MonthlyCloseJob(MonthlyClose close) {
        this.close = close;
    }

    @EventListener(ApplicationReadyEvent.class)
    void catchUp() {
        run();
    }

    @Scheduled(fixedDelayString = "${gezgin.leaderboard.close-interval:PT10M}",
            initialDelayString = "${gezgin.leaderboard.close-interval:PT10M}")
    void scheduled() {
        run();
    }

    private void run() {
        try {
            close.closeDueMonths();
        } catch (RuntimeException e) {
            // A failed run is retried at the next interval; it must never stop the scheduler or the startup.
            LOG.warn("Monthly close failed: {}", e.getClass().getSimpleName());
        }
    }
}
