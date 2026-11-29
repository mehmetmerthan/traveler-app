package com.gezgin.moderation;

import java.util.UUID;

/** The GraphQL types of {@code reportContent} (API_CONTRACT section 10, "Reports"). */
final class ReportTypes {

    private ReportTypes() {}

    /** {@code ReportTargetType} (BR-20.1). */
    enum ReportTargetType {
        USER,
        CHECKIN,
        COMMENT,
        PHOTO
    }

    /** {@code ReportReason} (BR-20.1). */
    enum ReportReason {
        SPAM,
        INAPPROPRIATE,
        HARASSMENT,
        FAKE,
        OTHER
    }

    /** {@code ReportStatus} (BR-20.2). */
    enum ReportStatus {
        OPEN,
        ACTIONED,
        DISMISSED
    }

    /** {@code ReportContentInput}. */
    record ReportContentInput(ReportTargetType targetType, String targetId, ReportReason reason, String note) {}

    /** {@code ReportPayload}. */
    record ReportPayload(UUID reportId, ReportStatus status, boolean alreadyReported) {}
}
