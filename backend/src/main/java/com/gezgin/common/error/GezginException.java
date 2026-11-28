package com.gezgin.common.error;

import java.util.Map;
import java.util.Objects;

/**
 * Base of all typed domain failures. Carries a stable {@link ErrorCode} and optional structured
 * details that are copied into the GraphQL error's {@code extensions}. The message is for logs and
 * developers only; clients rely on the code (API_CONTRACT section 5).
 */
public class GezginException extends RuntimeException {

    private final ErrorCode code;
    private final Map<String, Object> details;

    public GezginException(ErrorCode code, String message) {
        this(code, message, Map.of());
    }

    public GezginException(ErrorCode code, String message, Map<String, Object> details) {
        super(message);
        this.code = Objects.requireNonNull(code, "code");
        this.details = Map.copyOf(details);
    }

    public ErrorCode code() {
        return code;
    }

    /** Structured details for {@code extensions}; never contains internal information. */
    public Map<String, Object> details() {
        return details;
    }
}
