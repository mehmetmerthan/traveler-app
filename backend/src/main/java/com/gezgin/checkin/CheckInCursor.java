package com.gezgin.checkin;

import com.gezgin.common.error.ValidationFailedException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.UUID;

/**
 * The opaque cursor of the check-in lists (API_CONTRACT section 4): the position of a row in the order
 * {@code created_at desc, id desc}. The time is kept in whole microseconds, the precision of the database column, so a
 * cursor always compares exactly with the stored value. Clients never build or parse one.
 */
record CheckInCursor(long createdAtMicros, UUID id) {

    private static final String VERSION = "c1";
    /** 1970-01-01 to 9999-12-31 (UTC): what PostgreSQL's timestamptz and a real check-in time can be. */
    private static final long MIN_MICROS = 0L;
    private static final long MAX_MICROS = 253_402_300_799_999_999L;

    static CheckInCursor of(Instant createdAt, UUID id) {
        return new CheckInCursor(ChronoUnit.MICROS.between(Instant.EPOCH, createdAt), id);
    }

    Instant createdAt() {
        return Instant.EPOCH.plus(createdAtMicros, ChronoUnit.MICROS);
    }

    String encode() {
        String raw = VERSION + "|" + createdAtMicros + "|" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    /** Null or empty means "from the start"; a malformed cursor is {@code VALIDATION_FAILED} on {@code after}. */
    static CheckInCursor decode(String cursor) {
        if (cursor == null || cursor.isEmpty()) {
            return null;
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|", -1);
            if (parts.length != 3 || !VERSION.equals(parts[0])) {
                throw new IllegalArgumentException("shape");
            }
            long micros = Long.parseLong(parts[1]);
            if (micros < MIN_MICROS || micros > MAX_MICROS) {
                throw new IllegalArgumentException("range");
            }
            return new CheckInCursor(micros, UUID.fromString(parts[2]));
        } catch (IllegalArgumentException e) {
            throw new ValidationFailedException("after", "Cursor");
        }
    }
}
