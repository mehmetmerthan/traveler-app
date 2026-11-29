package com.gezgin.common.dev;

import com.gezgin.common.error.UnauthenticatedException;
import com.gezgin.common.security.CurrentUser;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Development-only REST control of the clock ({@code GET} and {@code POST /dev/clock}). The bean and the path exist only in the
 * {@code dev} profile; elsewhere the path is an unknown path like any other. The security chain asks for the role {@code ADMIN}
 * ({@code SecurityConfig}) and this controller checks the same role again against the account (defense in depth, D-047).
 *
 * <p>The answers are built here and never thrown: an exception would go to the error dispatch, which the security chain denies for
 * every path, and the status would turn into 401.
 */
@RestController
@Profile("dev")
@RequestMapping("/dev/clock")
class DevClockController {

    /** The state of the clock: the time the application sees, the system time and the offset between them. */
    record ClockState(Instant now, Instant realNow, long offsetSeconds) {}

    /** Exactly one of the three fields: an instant, an offset in seconds, or {@code reset: true}. */
    record ClockRequest(String instant, Long offsetSeconds, Boolean reset) {}

    /** The body of a 400 answer. */
    record Problem(String error) {}

    private final DevClock clock;

    DevClockController(DevClock clock) {
        this.clock = clock;
    }

    @GetMapping
    ResponseEntity<?> state() {
        if (!isAdmin()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        return ResponseEntity.ok(current());
    }

    @PostMapping
    ResponseEntity<?> set(@RequestBody ClockRequest request) {
        if (!isAdmin()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        int given = (request.instant() != null ? 1 : 0) + (request.offsetSeconds() != null ? 1 : 0)
                + (Boolean.TRUE.equals(request.reset()) ? 1 : 0);
        if (given != 1) {
            return ResponseEntity.badRequest().body(new Problem("Give exactly one of instant, offsetSeconds, reset"));
        }
        if (request.instant() != null) {
            try {
                clock.setInstant(Instant.parse(request.instant()));
            } catch (DateTimeParseException e) {
                return ResponseEntity.badRequest().body(new Problem("instant must be an ISO-8601 UTC instant"));
            }
        } else if (request.offsetSeconds() != null) {
            clock.setOffset(Duration.ofSeconds(request.offsetSeconds()));
        } else {
            clock.reset();
        }
        return ResponseEntity.ok(current());
    }

    private ClockState current() {
        return new ClockState(clock.instant(), clock.realInstant(), clock.offset().toSeconds());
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
