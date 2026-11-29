package com.gezgin.moderation;

import com.gezgin.common.error.NotImplementedException;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.stereotype.Controller;

/**
 * Stub resolver of {@code reportContent} (API_CONTRACT section 10, "Reports"). P4-05 replaces the body; until then the
 * operation answers NOT_IMPLEMENTED. It is not public.
 */
@Controller
class ReportController {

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

    @MutationMapping
    ReportPayload reportContent(@Argument ReportContentInput input) {
        throw new NotImplementedException("reportContent");
    }
}
