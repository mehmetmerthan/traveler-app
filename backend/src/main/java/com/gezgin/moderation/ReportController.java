package com.gezgin.moderation;

import com.gezgin.common.security.CurrentUser;
import com.gezgin.moderation.ReportTypes.ReportContentInput;
import com.gezgin.moderation.ReportTypes.ReportPayload;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.stereotype.Controller;

/**
 * Resolver of {@code reportContent} (API_CONTRACT section 10, "Reports"). Thin by design: the rules are in
 * {@link ReportService}. It is not public, so anonymous callers are answered UNAUTHENTICATED before it runs.
 */
@Controller
class ReportController {

    private final ReportService reports;

    ReportController(ReportService reports) {
        this.reports = reports;
    }

    @MutationMapping
    ReportPayload reportContent(@Argument ReportContentInput input) {
        return reports.report(CurrentUser.require().userId(), input);
    }
}
