package com.gezgin.checkin;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * What the gamification listeners award to one check-in: the accumulator carried by {@link CheckInCreated}.
 *
 * <p><b>How Phase 5 fills the result (binding for P5-02 to P5-04).</b> The listeners of {@link CheckInCreated} run
 * synchronously inside the check-in transaction and add what they award here: points lines
 * ({@link #addPoints}), badges earned ({@link #addNewBadge}), challenges completed ({@link #addCompletedChallenge})
 * and the progress of active challenges they changed ({@link #setChallengeProgress}). After the listeners returned,
 * the check-in service stores the snapshot ({@code toJson}) in {@code checkin.awards} (same transaction) and builds
 * {@code CheckInResult} from it: {@code points} is the sum of the lines, the three lists resolve the ids to
 * {@code BadgeSummary} and {@code ChallengeSummary} in the language of the request. A replay (BR-3.2) restores this
 * snapshot from {@code checkin.awards}, so it reproduces the original lines and the original ids, whatever happened to
 * the points or the challenges since. Challenge progress is a value at the time of the check-in, so a replay shows the
 * progress that was true then.
 *
 * <p>Points are accumulated per reason (one line per reason, in the order of {@link PointReason}). Not thread-safe:
 * one instance belongs to one request.
 */
public final class CheckInAwards {

    /** The progress of an active challenge after the check-in. */
    public record ChallengeProgress(UUID challengeId, int current) {}

    /** The stored form; unknown properties of later versions are ignored when reading. */
    record Snapshot(
            List<PointLine> points,
            List<UUID> newBadgeIds,
            List<UUID> completedChallengeIds,
            List<ChallengeProgress> challengeProgress) {}

    private static final JsonMapper JSON =
            JsonMapper.builder().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

    private final Map<PointReason, Integer> points = new EnumMap<>(PointReason.class);
    private final Set<UUID> newBadgeIds = new LinkedHashSet<>();
    private final Set<UUID> completedChallengeIds = new LinkedHashSet<>();
    private final Map<UUID, Integer> challengeProgress = new LinkedHashMap<>();

    /**
     * Adds {@code amount} points for {@code reason}; repeated calls for one reason add up. An amount of 0 (a badge worth
     * no points, BR-4.5) is a no-op: no line is created. A negative amount or {@code REVERSAL} is illegal.
     */
    public void addPoints(PointReason reason, int amount) {
        if (reason == PointReason.REVERSAL || amount < 0) {
            throw new IllegalArgumentException("A check-in result only carries positive awards");
        }
        if (amount == 0) {
            return;
        }
        points.merge(reason, amount, Integer::sum);
    }

    /** Records a badge earned by this check-in. */
    public void addNewBadge(UUID badgeId) {
        newBadgeIds.add(badgeId);
    }

    /** Records a challenge completed by this check-in. */
    public void addCompletedChallenge(UUID challengeId) {
        completedChallengeIds.add(challengeId);
    }

    /** Records the new progress of an active challenge this check-in changed. */
    public void setChallengeProgress(UUID challengeId, int current) {
        challengeProgress.put(challengeId, current);
    }

    /** The points lines in the order of {@link PointReason}. */
    public List<PointLine> pointLines() {
        List<PointLine> lines = new ArrayList<>();
        points.forEach((reason, amount) -> lines.add(new PointLine(reason, amount)));
        return lines;
    }

    /** The sum of the points lines. */
    public int pointsTotal() {
        return points.values().stream().mapToInt(Integer::intValue).sum();
    }

    public List<UUID> newBadgeIds() {
        return List.copyOf(newBadgeIds);
    }

    public List<UUID> completedChallengeIds() {
        return List.copyOf(completedChallengeIds);
    }

    public List<ChallengeProgress> challengeProgress() {
        List<ChallengeProgress> result = new ArrayList<>();
        challengeProgress.forEach((id, current) -> result.add(new ChallengeProgress(id, current)));
        return result;
    }

    /** True when nothing was awarded (everything before Phase 5, and every non-scoring check-in). */
    public boolean isEmpty() {
        return points.isEmpty() && newBadgeIds.isEmpty() && completedChallengeIds.isEmpty()
                && challengeProgress.isEmpty();
    }

    /** The stored form, for {@code checkin.awards}. */
    String toJson() {
        return JSON.writeValueAsString(new Snapshot(pointLines(), newBadgeIds(), completedChallengeIds(),
                challengeProgress()));
    }

    /** Restores an accumulator from {@code checkin.awards}; an empty object gives an empty accumulator. */
    static CheckInAwards fromJson(String json) {
        CheckInAwards awards = new CheckInAwards();
        if (json == null || json.isBlank()) {
            return awards;
        }
        Snapshot snapshot = JSON.readValue(json, Snapshot.class);
        if (snapshot.points() != null) {
            snapshot.points().forEach(line -> awards.addPoints(line.reason(), line.amount()));
        }
        if (snapshot.newBadgeIds() != null) {
            snapshot.newBadgeIds().forEach(awards::addNewBadge);
        }
        if (snapshot.completedChallengeIds() != null) {
            snapshot.completedChallengeIds().forEach(awards::addCompletedChallenge);
        }
        if (snapshot.challengeProgress() != null) {
            snapshot.challengeProgress().forEach(p -> awards.setChallengeProgress(p.challengeId(), p.current()));
        }
        return awards;
    }
}
