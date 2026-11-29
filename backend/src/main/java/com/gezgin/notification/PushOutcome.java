package com.gezgin.notification;

/**
 * What happened to one message handed to a {@link PushSender}.
 *
 * @param token the token of the message
 * @param status the result
 */
public record PushOutcome(String token, Status status) {

    /** The result of one message. */
    public enum Status {
        /** The push service accepted the message. */
        SENT,
        /** The push service says the device no longer exists: stop sending to this token. */
        DEVICE_NOT_REGISTERED,
        /** Any other problem: the message was not delivered. */
        FAILED
    }

    @Override
    public String toString() {
        return "PushOutcome[" + status + "]";
    }
}
