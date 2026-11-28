package com.gezgin.media;

/** What an uploaded image is attached to (DATA_MODEL section 3). Stored as the {@code attached_to_type} text. */
public enum AttachmentType {
    /** The profile picture of a user; the target id is the user id. */
    AVATAR,
    /** The cover photo of a user; the target id is the user id. */
    COVER,
    /** A photo of a check-in (Phase 3); the target id is the check-in id. */
    CHECKIN
}
