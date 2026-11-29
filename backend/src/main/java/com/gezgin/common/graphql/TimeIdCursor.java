package com.gezgin.common.graphql;

import com.gezgin.common.error.ValidationFailedException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.UUID;

/**
 * The opaque cursor of lists ordered by a time and then an id, both ascending or both descending as the list says (the
 * cursor only names a position; the query chooses the comparison). API_CONTRACT section 4: the people lists,
 * requests, blocked users, likers, comments and, later, notifications. The time is kept in whole microseconds, the
 * precision of the database column, so a cursor always compares exactly with the stored value. Clients never build or
 * parse one; a malformed one is {@code VALIDATION_FAILED} on {@code after}.
 */
public record TimeIdCursor(long micros, UUID id) {

    private static final String VERSION = "t1";
    /** 1970-01-01 to 9999-12-31 (UTC): what PostgreSQL's timestamptz can hold. */
    private static final long MIN_MICROS = 0L;
    private static final long MAX_MICROS = 253_402_300_799_999_999L;

    /** The cursor that points at the row with this time and id. */
    public static TimeIdCursor of(Instant time, UUID id) {
        return new TimeIdCursor(ChronoUnit.MICROS.between(Instant.EPOCH, time), id);
    }

    /** The time of the row. */
    public Instant time() {
        return Instant.EPOCH.plus(micros, ChronoUnit.MICROS);
    }

    public String encode() {
        String raw = VERSION + "|" + micros + "|" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    /** Null or empty means "from the start". */
    public static TimeIdCursor decode(String cursor) {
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
            return new TimeIdCursor(micros, UUID.fromString(parts[2]));
        } catch (IllegalArgumentException e) {
            throw new ValidationFailedException("after", "Cursor");
        }
    }
}
