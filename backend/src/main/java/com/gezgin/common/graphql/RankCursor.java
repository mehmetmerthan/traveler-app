package com.gezgin.common.graphql;

import com.gezgin.common.error.ValidationFailedException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

/**
 * The opaque cursor of lists ordered by match quality or popularity rather than by time (API_CONTRACT section 11, P4-01:
 * "its cursor encodes the rank tuple"): user search, city search and the explore and city place lists. It names a position
 * as the ascending sort tuple ({@code rank}, {@code key}, {@code tie}): the query decides what the three mean (a prefix or
 * contains rank, a distance, a negated recent check-in count) and compares with a row-wise {@code >}. Clients never build
 * or parse one; a malformed one is {@code VALIDATION_FAILED} on {@code after}.
 */
public record RankCursor(long rank, String key, String tie) {

    private static final String VERSION = "r1";

    public String encode() {
        String raw = VERSION + "|" + rank + "|" + b64(key) + "|" + b64(tie);
        return b64(raw);
    }

    /** Null or empty means "from the start". */
    public static RankCursor decode(String cursor) {
        if (cursor == null || cursor.isEmpty()) {
            return null;
        }
        try {
            String[] parts = unb64(cursor).split("[|]", -1);
            if (parts.length != 4 || !VERSION.equals(parts[0])) {
                throw new IllegalArgumentException("shape");
            }
            return new RankCursor(Long.parseLong(parts[1]), unb64(parts[2]), unb64(parts[3]));
        } catch (IllegalArgumentException e) {
            throw new ValidationFailedException("after", "Cursor");
        }
    }

    /** The tie part as an id; a cursor whose tie is not a UUID is malformed. */
    public UUID tieAsId() {
        try {
            return UUID.fromString(tie);
        } catch (IllegalArgumentException e) {
            throw new ValidationFailedException("after", "Cursor");
        }
    }

    private static String b64(String text) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    private static String unb64(String text) {
        return new String(Base64.getUrlDecoder().decode(text), StandardCharsets.UTF_8);
    }
}
