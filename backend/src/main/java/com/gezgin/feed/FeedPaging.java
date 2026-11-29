package com.gezgin.feed;

import com.gezgin.common.error.ValidationFailedException;
import java.util.UUID;

/** Argument checks shared by the likes and comments operations (API_CONTRACT sections 4 and 10). */
final class FeedPaging {

    static final int DEFAULT_PAGE_SIZE = 20;
    static final int MAX_PAGE_SIZE = 50;

    private FeedPaging() {}

    /** {@code first}: 1 to 50, default 20; anything else is {@code VALIDATION_FAILED} on {@code first}. */
    static int pageSize(Integer first) {
        int size = first == null ? DEFAULT_PAGE_SIZE : first;
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationFailedException("first", "Range");
        }
        return size;
    }

    /** An id argument; a malformed value is {@code VALIDATION_FAILED} on {@code field} with rule {@code Format}. */
    static UUID requireId(String raw, String field) {
        try {
            return UUID.fromString(raw.strip());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new ValidationFailedException(field, "Format");
        }
    }
}
