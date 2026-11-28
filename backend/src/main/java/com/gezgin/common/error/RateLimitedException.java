package com.gezgin.common.error;

import java.util.Map;

/** Too many requests: {@code RATE_LIMITED} with {@code retryAfterSeconds}. */
public class RateLimitedException extends GezginException {

    public RateLimitedException(long retryAfterSeconds) {
        super(ErrorCode.RATE_LIMITED, "Too many requests", Map.of("retryAfterSeconds", retryAfterSeconds));
    }
}
