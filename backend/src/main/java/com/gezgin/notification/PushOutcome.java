package com.gezgin.notification;

/**
 * What happened to one message handed to a {@link PushSender}.
 *
 * @param token the token of the message
 * @param status the result
 * @param receiptId the id under which the push service reports the later delivery result (the Expo ticket id), or null
 *     when the adapter has none; only a {@link Status#SENT} message can carry one
 */
public record PushOutcome(String token, Status status, String receiptId) {

    /** The result of one message. */
    public enum Status {
        /** The push service accepted the message. */
        SENT,
        /** The push service says the device no longer exists: stop sending to this token. */
        DEVICE_NOT_REGISTERED,
        /** Any other problem: the message was not delivered. */
        FAILED
    }

    /** An outcome without a receipt id. */
    public PushOutcome(String token, Status status) {
        this(token, status, null);
    }

    @Override
    public String toString() {
        return "PushOutcome[" + status + "]";
    }
}
