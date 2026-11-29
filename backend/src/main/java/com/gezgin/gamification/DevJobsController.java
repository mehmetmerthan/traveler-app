package com.gezgin.gamification;

import com.gezgin.common.error.UnauthenticatedException;
import com.gezgin.common.security.CurrentUser;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Development-only trigger of the due jobs ({@code POST /dev/jobs/run}): the monthly-close catch-up ({@link MonthlyClose}) and the
 * challenge instance generation ({@link ChallengeInstanceService}), both for the time of the injected clock, so a run after a move of
 * the development clock does at once what the schedulers would do within the hour. Exists only in the {@code dev} profile, next to
 * the clock control ({@code com.gezgin.common.dev.DevClockController}); the security chain and this controller both require the
 * role {@code ADMIN}.
 */
@RestController
@Profile("dev")
@RequestMapping("/dev/jobs")
class DevJobsController {

    /** What one run did. */
    record JobsResult(List<String> closedMonths, int challengeInstancesCreated) {}

    private final MonthlyClose close;
    private final ChallengeInstanceService instances;

    DevJobsController(MonthlyClose close, ChallengeInstanceService instances) {
        this.close = close;
        this.instances = instances;
    }

    @PostMapping("/run")
    ResponseEntity<?> run() {
        if (!isAdmin()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        List<String> closed = close.closeDueMonths();
        int created = instances.ensureInstances();
        return ResponseEntity.ok(new JobsResult(closed, created));
    }

    /** The role is checked again here, besides the security chain (defense in depth). */
    private static boolean isAdmin() {
        try {
            return "ADMIN".equals(CurrentUser.require().role());
        } catch (UnauthenticatedException e) {
            return false;
        }
    }
}
