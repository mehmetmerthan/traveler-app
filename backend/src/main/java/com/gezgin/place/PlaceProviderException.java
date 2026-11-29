package com.gezgin.place;

/**
 * A provider call failed. The message is safe to log: it never carries the API key or the request. Callers fall back to
 * stored places; the failure never reaches the client.
 */
public class PlaceProviderException extends RuntimeException {

    /** Why the call failed. */
    public enum Kind { UNAVAILABLE, REJECTED, QUOTA_EXCEEDED, BAD_RESPONSE }

    private final Kind kind;

    public PlaceProviderException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public PlaceProviderException(Kind kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
