package com.gezgin.media;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs the unattached-media cleanup (BR-17.3) once at startup, so a long downtime is caught up at once, and then every
 * {@code gezgin.media.cleanup.interval}. The work is {@link MediaService#cleanupUnattached()}, which is idempotent, so
 * overlapping runs or several instances are harmless.
 */
@Component
class MediaCleanupJob {

    private static final Logger LOG = LoggerFactory.getLogger(MediaCleanupJob.class);

    private final MediaService media;

    MediaCleanupJob(MediaService media) {
        this.media = media;
    }

    @EventListener(ApplicationReadyEvent.class)
    void catchUp() {
        run();
    }

    @Scheduled(fixedDelayString = "${gezgin.media.cleanup.interval:PT1H}",
            initialDelayString = "${gezgin.media.cleanup.interval:PT1H}")
    void scheduled() {
        run();
    }

    private void run() {
        try {
            media.cleanupUnattached();
        } catch (RuntimeException e) {
            // A failed run is retried at the next interval; it must never stop the scheduler or the startup.
            LOG.warn("Media cleanup failed: {}", e.getClass().getSimpleName());
        }
    }
}
