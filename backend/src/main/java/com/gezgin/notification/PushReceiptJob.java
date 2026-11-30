package com.gezgin.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Runs {@link PushReceiptService#poll()} every {@code gezgin.push.receipts.interval} (D-071). */
@Component
class PushReceiptJob {

    private static final Logger LOG = LoggerFactory.getLogger(PushReceiptJob.class);

    private final PushReceiptService receipts;

    PushReceiptJob(PushReceiptService receipts) {
        this.receipts = receipts;
    }

    @Scheduled(fixedDelayString = "${gezgin.push.receipts.interval:PT5M}",
            initialDelayString = "${gezgin.push.receipts.interval:PT5M}")
    void scheduled() {
        try {
            receipts.poll();
        } catch (RuntimeException e) {
            // A failed run is retried at the next interval; it must never stop the scheduler.
            LOG.warn("Push receipt poll failed ({})", e.getClass().getSimpleName());
        }
    }
}
