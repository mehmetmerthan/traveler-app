package com.gezgin.gamification;

import com.gezgin.checkin.CheckInAwards;
import com.gezgin.checkin.CheckInCreated;
import com.gezgin.checkin.CheckInDeleted;
import com.gezgin.checkin.PointReason;
import com.gezgin.gamification.ChallengeRepository.Listed;
import com.gezgin.gamification.ChallengeRepository.UserRow;
import com.gezgin.gamification.GamificationViews.ChallengeRuleType;
import com.gezgin.notification.NotificationDirectory;
import com.gezgin.notification.NotificationDirectory.NewNotification;
import com.gezgin.notification.NotificationType;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The challenge engine (BR-9, BR-5 steps 6 and 7, BR-6.6): updates the progress of a user's challenges inside the transaction
 * of the check-in, completes each challenge exactly once with its reward, and recomputes active challenges when a check-in is
 * deleted.
 *
 * <p><b>Progress is recomputed, never incremented.</b> For every instance running at the time of the check-in the progress is
 * counted from the stored scoring-eligible, non-deleted check-ins created inside the instance window ({@link ChallengeMetrics}),
 * so the same code serves creation and deletion and a repeat changes nothing. A non-scoring check-in never advances anything
 * (BR-1.5). A user without a row for an instance has progress 0 (BR-9.2: rows are created by the first relevant check-in); the
 * recount also covers check-ins that were created before the instance existed.
 *
 * <p><b>Completion (BR-9.4).</b> When the count reaches the target the row moves from ACTIVE to COMPLETED by one conditional
 * statement; only the caller that made the transition awards the points ({@link PointLedger#award}, also idempotent by
 * BR-4.3), counts the challenge, grants the optional reward badge ({@link BadgeEngine#grantReward}) and creates the
 * {@code CHALLENGE_COMPLETED} notification (savepoint: a notification problem never fails the check-in). If a reward badge was
 * granted, {@link BadgeEngine#reevaluate} runs once (BR-5 step 7) and the challenges that count badges are looked at again;
 * the loop ends when a round grants no badge.
 *
 * <p><b>Locks.</b> Everything starts with the account and statistics row locks of the user ({@code PointRepository.lockStats},
 * DATA_MODEL section 10 order): one user's check-ins, completions and an account deletion run one after the other, which is also
 * what keeps a challenge from being completed twice by concurrent check-ins.
 */
@Service
class ChallengeEngine {

    private final ChallengeRepository repository;
    private final PointRepository pointRepository;
    private final PointLedger ledger;
    private final BadgeEngine badges;
    private final NotificationDirectory notifications;
    private final Clock clock;
    private final ZoneId appZone;
    private final ChallengeInstanceService instances;
    private final boolean ensureOnCheckIn;

    ChallengeEngine(ChallengeRepository repository, PointRepository pointRepository, PointLedger ledger,
            BadgeEngine badges, NotificationDirectory notifications, Clock clock, ZoneId appZoneId,
            ChallengeInstanceService instances,
            @org.springframework.beans.factory.annotation.Value("${gezgin.challenges.ensure-on-check-in:true}")
            boolean ensureOnCheckIn) {
        this.instances = instances;
        this.ensureOnCheckIn = ensureOnCheckIn;
        this.repository = repository;
        this.pointRepository = pointRepository;
        this.ledger = ledger;
        this.badges = badges;
        this.notifications = notifications;
        this.clock = clock;
        this.appZone = appZoneId;
    }

    /** BR-5 steps 6 and 7 for the check-in being created; what changes is added to {@code event.awards()}. */
    @Transactional
    void onCheckInCreated(CheckInCreated event) {
        if (!event.scoringEligible() || !pointRepository.lockStats(event.userId())) {
            return;
        }
        Instant at = event.createdAt().truncatedTo(ChronoUnit.MICROS);
        // The job runs on a schedule, so a check-in just after a month starts may find no instance yet. Generating here is idempotent
        // (unique key, ON CONFLICT DO NOTHING) and cannot deadlock: it holds only challenge rows, in template code order, as the job
        // does, and neither takes a user row after them; a concurrent run just waits for the first insert of the same key.
        if (ensureOnCheckIn && repository.hasTemplateWithoutRunningInstance(at)) {
            instances.ensureInstances(at);
        }
        List<ChallengeDefinition> running = repository.running(at);
        if (running.isEmpty()) {
            return;
        }
        Map<UUID, UserRow> rows = repository.userRows(event.userId(), running.stream().map(ChallengeDefinition::id).toList());
        int granted = pass(event, at, running, rows, false);
        // BR-5 step 7: a reward badge may complete a badge-count rule of a badge or challenge, so the badge rules run once more
        // and then the challenges that count badges. Each round must grant a new reward badge to go on, so it ends.
        for (int round = 0; granted > 0 && round < running.size(); round++) {
            badges.reevaluate(event.userId(), event.checkInId(), at, event.awards());
            granted = pass(event, at, running, rows, true);
        }
    }

    /**
     * One look at the running instances.
     *
     * @param badgeRulesOnly look only at the challenges that count badges (the second and later rounds)
     * @return the number of reward badges granted in this pass
     */
    private int pass(CheckInCreated event, Instant at, List<ChallengeDefinition> running, Map<UUID, UserRow> rows,
            boolean badgeRulesOnly) {
        ChallengeMetrics metrics = new ChallengeMetrics(repository, event.userId(), appZone.getId());
        int granted = 0;
        for (ChallengeDefinition challenge : running) {
            UserRow row = rows.get(challenge.id());
            if ((row != null && row.completed())
                    || (badgeRulesOnly && challenge.rule().type() != ChallengeRuleType.BADGES_EARNED)) {
                continue;
            }
            int stored = row == null ? 0 : row.progress();
            int current = metrics.progress(challenge);
            if (current >= challenge.rule().target()) {
                granted += complete(event, at, challenge, rows);
            } else if (current != stored) {
                repository.saveProgress(event.userId(), challenge.id(), current, challenge.rule().target(), at);
                rows.put(challenge.id(), new UserRow(challenge.id(), current, challenge.rule().target(), false, null));
                event.awards().setChallengeProgress(challenge.id(), current);
            }
        }
        return granted;
    }

    /** The one transition to COMPLETED and what comes with it; returns 1 when a reward badge was granted. */
    private int complete(CheckInCreated event, Instant at, ChallengeDefinition challenge, Map<UUID, UserRow> rows) {
        UUID userId = event.userId();
        int target = challenge.rule().target();
        if (!repository.complete(userId, challenge.id(), target, at)) {
            return 0;
        }
        rows.put(challenge.id(), new UserRow(challenge.id(), target, target, true, at));
        repository.incrementCompleted(userId);
        CheckInAwards awards = event.awards();
        int recorded = ledger.award(userId, PointReason.CHALLENGE_COMPLETED, PointSourceType.USER_CHALLENGE,
                challenge.id().toString(), challenge.rewardPoints(), at);
        awards.addPoints(PointReason.CHALLENGE_COMPLETED, recorded);
        awards.addCompletedChallenge(challenge.id());
        notifications.createSafely(new NewNotification(userId, NotificationType.CHALLENGE_COMPLETED, null, null, null, null,
                challenge.id(), null));
        if (challenge.rewardBadgeId() != null
                && badges.grantReward(userId, challenge.rewardBadgeId(), event.checkInId(), at, awards).isPresent()) {
            return 1;
        }
        return 0;
    }

    /**
     * BR-6.6: recomputes the progress of the user's uncompleted challenges that are running now from the remaining check-ins.
     * Completed challenges and their rewards stay. A deletion can only lower a count (a city counts as new only when the user
     * had no check-in, deleted ones included, before the window), and it never completes a challenge: a count that somehow
     * reached the target is kept one below it.
     */
    @Transactional
    void onCheckInDeleted(CheckInDeleted event) {
        if (!event.wasScoringEligible() || !pointRepository.lockStats(event.userId())) {
            return;
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        List<Listed> active = repository.incompleteRunning(event.userId(), now);
        if (active.isEmpty()) {
            return;
        }
        ChallengeMetrics metrics = new ChallengeMetrics(repository, event.userId(), appZone.getId());
        for (Listed listed : active) {
            ChallengeDefinition challenge = listed.challenge();
            int target = challenge.rule().target();
            int recomputed = Math.min(metrics.progress(challenge), target - 1);
            if (recomputed != listed.row().progress()) {
                repository.saveProgress(event.userId(), challenge.id(), recomputed, target, now);
            }
        }
    }
}
