package com.gezgin.notification;

import com.gezgin.notification.PushOutcome.Status;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Follow-up of accepted pushes (D-071, P6-05). The push service answers a send with a ticket id; the receipt, available about
 * {@code gezgin.push.receipts.delay} later, says whether the device network took the message. {@link #remember} stores the
 * ticket ids of a delivery, {@link #poll} asks for the receipts that are due and removes the token of every device the
 * service reports as gone ({@code DeviceNotRegistered}). A ticket without a receipt after
 * {@code gezgin.push.receipts.max-age} (the service keeps receipts 24 hours) is dropped. Several instances may poll: one run
 * at a time holds an advisory lock, and the work is idempotent anyway.
 */
@Service
class PushReceiptService {

    private static final Logger LOG = LoggerFactory.getLogger(PushReceiptService.class);
    /** First key of the advisory lock of one poll run (the second key is 0). */
    private static final int POLL_LOCK = 0x70725243;

    private final JdbcClient jdbc;
    private final PushSender sender;
    private final PushProperties properties;
    private final Clock clock;

    PushReceiptService(JdbcClient jdbc, PushSender sender, PushProperties properties, Clock clock) {
        this.jdbc = jdbc;
        this.sender = sender;
        this.properties = properties;
        this.clock = clock;
    }

    /** Stores the receipt ids of the accepted messages of a delivery. Outcomes without one are ignored. */
    @Transactional
    void remember(List<PushOutcome> outcomes) {
        Timestamp now = Timestamp.from(clock.instant().truncatedTo(ChronoUnit.MICROS));
        for (PushOutcome outcome : outcomes) {
            if (outcome.status() == Status.SENT && outcome.receiptId() != null) {
                jdbc.sql("INSERT INTO push_receipt (receipt_id, token, sent_at) VALUES (:id, :token, :now) ON CONFLICT DO NOTHING")
                        .param("id", outcome.receiptId()).param("token", outcome.token()).param("now", now).update();
            }
        }
    }

    /**
     * Reads the receipts that are due and applies them. Returns the number of tokens removed.
     */
    @Transactional
    int poll() {
        Boolean locked = jdbc.sql("SELECT pg_try_advisory_xact_lock(:key, 0)").param("key", POLL_LOCK)
                .query(Boolean.class).single();
        if (!Boolean.TRUE.equals(locked)) {
            return 0;
        }
        // A ticket whose token is gone (signed out, account deleted, already removed) has nothing left to act on.
        jdbc.sql("DELETE FROM push_receipt r WHERE NOT EXISTS (SELECT 1 FROM push_token t WHERE t.token = r.token)").update();
        Instant now = clock.instant();
        PushProperties.Receipts settings = properties.receipts();
        // Tickets the service no longer keeps a receipt for are dropped first.
        jdbc.sql("DELETE FROM push_receipt WHERE sent_at < :limit").param("limit", Timestamp.from(now.minus(settings.maxAge())))
                .update();
        List<Row> due = jdbc.sql("""
                SELECT receipt_id, token FROM push_receipt WHERE sent_at <= :due ORDER BY sent_at, receipt_id LIMIT :batch
                """).param("due", Timestamp.from(now.minus(settings.delay()))).param("batch", settings.batchSize())
                .query((rs, n) -> new Row(rs.getString(1), rs.getString(2))).list();
        if (due.isEmpty()) {
            return 0;
        }
        Map<String, Status> receipts = sender.receipts(due.stream().map(Row::id).toList());
        int removed = 0;
        for (Row row : due) {
            Status status = receipts.get(row.id());
            if (status == null) {
                continue; // not ready yet: asked again at the next run, until max-age
            }
            if (status == Status.DEVICE_NOT_REGISTERED) {
                removed += jdbc.sql("DELETE FROM push_token WHERE token = :token").param("token", row.token()).update();
            }
            jdbc.sql("DELETE FROM push_receipt WHERE receipt_id = :id").param("id", row.id()).update();
        }
        if (removed > 0) {
            LOG.info("Push receipts: {} token(s) removed because the device is gone", removed);
        }
        return removed;
    }

    private record Row(String id, String token) {}
}
