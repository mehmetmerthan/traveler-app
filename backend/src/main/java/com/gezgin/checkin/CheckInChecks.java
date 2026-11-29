package com.gezgin.checkin;

import com.gezgin.place.PlaceDirectory.PlaceInfo;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * The pure parts of the check-in rules (BR-1.3, BR-3.7 to BR-3.10): no database, no clock, no settings; every number
 * is an argument that the caller reads from {@code RuntimeSettings} (BR-2). Unit-tested on their own.
 */
final class CheckInChecks {

    private CheckInChecks() {}

    /**
     * The city of a place (BR-1.3): the province plate code in Turkey (null when the place has no province), else
     * the country code, a colon and the first-level administrative area (null when the place has none).
     */
    static String cityKey(PlaceInfo place) {
        if ("TR".equals(place.countryCode())) {
            return place.provinceCode();
        }
        String area = place.adminArea() == null ? "" : place.adminArea().strip();
        return area.isEmpty() ? null : place.countryCode() + ":" + area;
    }

    /**
     * Seconds until a limit over a sliding window lets one more event in (BR-3.7). {@code inWindow} holds the times of the
     * events inside the window, oldest first; the limit is reached when there are {@code max} or more of them. The viewer
     * must wait until only {@code max - 1} remain, which happens when the (n - max + 1)th oldest leaves the window.
     * At least 1.
     */
    static long slidingRetryAfterSeconds(List<Instant> inWindow, int max, Duration window, Instant now) {
        int leaving = inWindow.size() - max + 1;
        if (leaving < 1 || leaving > inWindow.size()) {
            return Math.max(1, window.toSeconds());
        }
        return secondsUntil(now, inWindow.get(leaving - 1).plus(window));
    }

    /** Whole seconds from {@code now} until {@code target}, rounded up, at least 1. */
    static long secondsUntil(Instant now, Instant target) {
        Duration wait = Duration.between(now, target);
        long seconds = wait.toSeconds() + (wait.toNanosPart() > 0 ? 1 : 0);
        return Math.max(1, seconds);
    }

    /**
     * BR-3.9: the distance between the two check-ins is above {@code minDistanceKm} and the implied speed is above
     * {@code maxSpeedKmh}. No elapsed time at all (a check-in in the same instant) is an unbounded speed.
     */
    static boolean implausibleTravel(double distanceKm, Duration elapsed, int minDistanceKm, int maxSpeedKmh) {
        if (distanceKm <= minDistanceKm) {
            return false;
        }
        double hours = elapsed.toNanos() / 3_600_000_000_000.0;
        return hours <= 0 || distanceKm / hours > maxSpeedKmh;
    }

    /**
     * The one reason reported when several apply (decision of P3-03): the most serious first, because the reason is
     * what the user is told and a mocked location explains the other two. Null when none applies.
     */
    static NonScoringReason reason(boolean mocked, boolean implausible, boolean cooldown) {
        if (mocked) {
            return NonScoringReason.MOCKED_LOCATION;
        }
        if (implausible) {
            return NonScoringReason.IMPLAUSIBLE_TRAVEL;
        }
        return cooldown ? NonScoringReason.SAME_PLACE_COOLDOWN : null;
    }
}
