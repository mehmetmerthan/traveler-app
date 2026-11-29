package com.gezgin.gamification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs the instance generation (BR-9.1) once at startup, so the current period always has its instances and a long downtime
 * is caught up at once, and then every {@code gezgin.challenges.generation-interval} (hourly by default, so a new month has its
 * instances within the hour of its start). The work is {@link ChallengeInstanceService#ensureInstances()}, which is idempotent,
 * so overlapping runs or several instances are harmless (BR-22.5).
 */
@Component
class ChallengeInstanceJob {

    private static final Logger LOG = LoggerFactory.getLogger(ChallengeInstanceJob.class);

    private final ChallengeInstanceService instances;

    ChallengeInstanceJob(ChallengeInstanceService instances) {
        this.instances = instances;
    }

    @EventListener(ApplicationReadyEvent.class)
    void catchUp() {
        run();
    }

    @Scheduled(fixedDelayString = "${gezgin.challenges.generation-interval:PT1H}",
            initialDelayString = "${gezgin.challenges.generation-interval:PT1H}")
    void scheduled() {
        run();
    }

    private void run() {
        try {
            instances.ensureInstances();
        } catch (RuntimeException e) {
            // A failed run is retried at the next interval; it must never stop the scheduler or the startup.
            LOG.warn("Challenge instance generation failed: {}", e.getClass().getSimpleName());
        }
    }
}
