package com.gezgin.gamification;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntSupplier;

/**
 * The progress of one user in the instances of one evaluation (BR-9.3, BR-9.7), read from the stored check-ins when first asked
 * and remembered for the rest of the evaluation, so instances that measure the same thing over the same window cost one
 * statement. Always recomputed from the check-ins, never incremented, so the same code serves a new check-in and a deletion
 * (BR-6.6) and a repeated evaluation changes nothing.
 */
final class ChallengeMetrics {

    private final ChallengeRepository repository;
    private final UUID userId;
    private final String zone;
    private final Map<String, Integer> memo = new HashMap<>();

    ChallengeMetrics(ChallengeRepository repository, UUID userId, String zone) {
        this.repository = repository;
        this.userId = userId;
        this.zone = zone;
    }

    /** What the user has toward the challenge, within [0, target] (BR-9.7). */
    int progress(ChallengeDefinition challenge) {
        return Math.max(0, Math.min(raw(challenge), challenge.rule().target()));
    }

    private int raw(ChallengeDefinition challenge) {
        ChallengeRule rule = challenge.rule();
        var from = challenge.startsAt();
        var to = challenge.endsAt();
        String window = from.toEpochMilli() + "-" + to.toEpochMilli();
        return switch (rule.type()) {
            case TOTAL_CHECKINS -> memo("total:" + window, () -> repository.totalCheckIns(userId, from, to));
            case PHOTO_CHECKINS -> memo("photo:" + window, () -> repository.photoCheckIns(userId, from, to));
            case CHECKINS_IN_HOURS -> memo("hours:" + rule.fromHour() + "-" + rule.toHour() + ":" + window,
                    () -> repository.hourWindowCheckIns(userId, from, to, rule.fromHour(), rule.toHour(), zone));
            case WEEKEND_CHECKINS -> memo("weekend:" + window, () -> repository.weekendCheckIns(userId, from, to, zone));
            case CONSECUTIVE_DAYS -> memo("days:" + window,
                    () -> longestRun(repository.checkInDays(userId, from, to, zone)));
            case CATEGORY_DISTINCT_PLACES -> memo("categories:" + rule.categories().stream().map(Enum::name).sorted().toList()
                    + ":" + window, () -> repository.categoryPlaces(userId, from, to, rule.categories()));
            case BADGES_EARNED -> memo("badges:" + window, () -> repository.collectionBadges(userId, from, to));
            case NEW_CITIES -> memo("cities:" + window, () -> repository.newCities(userId, from, to));
        };
    }

    /** The longest run of consecutive calendar days in an ascending list of distinct days (CHL-5: several check-ins on one day count once). */
    static int longestRun(List<LocalDate> days) {
        int best = 0;
        int run = 0;
        LocalDate previous = null;
        for (LocalDate day : days) {
            run = previous != null && previous.plusDays(1).equals(day) ? run + 1 : 1;
            best = Math.max(best, run);
            previous = day;
        }
        return best;
    }

    private int memo(String key, IntSupplier supplier) {
        return memo.computeIfAbsent(key, k -> supplier.getAsInt());
    }
}
