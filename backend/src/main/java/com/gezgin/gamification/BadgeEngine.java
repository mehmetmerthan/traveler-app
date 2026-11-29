package com.gezgin.gamification;

import com.gezgin.checkin.CheckInAwards;
import com.gezgin.checkin.CheckInCreated;
import com.gezgin.checkin.NonScoringReason;
import com.gezgin.common.geo.GeoDistance;
import com.gezgin.gamification.GamificationViews.BadgeRuleType;
import com.gezgin.notification.NotificationDirectory;
import com.gezgin.notification.NotificationDirectory.NewNotification;
import com.gezgin.notification.NotificationType;
import com.gezgin.place.PlaceDirectory;
import com.gezgin.place.PlaceDirectory.PlaceInfo;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The badge engine (BR-7, BR-5 steps 5 and 7): decides which badges a user has earned, records each exactly once, awards
 * its points and creates its notification, always inside the caller's transaction (BR-22.3).
 *
 * <p><b>Entry points.</b>
 * <ul>
 *   <li>{@link #evaluateCheckIn}: BR-5 step 5, called by the listener of {@code CheckInCreated} (order
 *       {@link GamificationOrder#BADGES}). Landmark and city badges are decided by the check-in's place and need a valid
 *       check-in without a moderation flag (BR-7.4: not MOCKED_LOCATION or IMPLAUSIBLE_TRAVEL); count-based badges are re-counted from the user's scoring-eligible check-ins and only when this
 *       check-in is scoring-eligible (BR-1.5).
 *   <li>{@link #reevaluate}: BR-5 step 7 and BR-7.7 for the challenge engine (P5-04): after it granted a badge, the count-based
 *       rules are evaluated once more from the stored check-ins. It is idempotent: a badge already held is skipped, so
 *       nothing is awarded twice however often it runs.
 *   <li>{@link #grantReward}: a challenge's reward badge (BR-9.4), with the badge's points and its notification.
 *   <li>{@link #grantMonthlyWinner}: the badge of a monthly rank (BR-11, P5-05): once per (user, badge, month), 0 points, no
 *       {@code BADGE_EARNED} notification (the close sends {@code MONTHLY_CHAMPION}), not counted in the collection.
 * </ul>
 *
 * <p><b>Locks and idempotency.</b> Every grant first takes the account and statistics row locks of the user
 * ({@code PointRepository.lockStats}, DATA_MODEL section 10 order), so grants of one user run one after the other and an
 * account deletion is waited for instead of racing; the {@code uq_earned_badge} constraint and the points key
 * (BR-4.3) are the final guards (BR-22.2). Nothing here holds a threshold, an amount or a zone: the rules come from
 * {@code badge.rule_params}, the amounts from {@code badge.reward_points} or {@code point_rule}.
 */
@Service
public class BadgeEngine {

    private final BadgeRepository repository;
    private final PointRepository pointRepository;
    private final PointLedger ledger;
    private final PlaceDirectory places;
    private final NotificationDirectory notifications;
    private final ZoneId appZone;

    BadgeEngine(BadgeRepository repository, PointRepository pointRepository, PointLedger ledger, PlaceDirectory places,
            NotificationDirectory notifications, ZoneId appZoneId) {
        this.repository = repository;
        this.pointRepository = pointRepository;
        this.ledger = ledger;
        this.places = places;
        this.notifications = notifications;
        this.appZone = appZoneId;
    }

    /**
     * BR-5 step 5 for the check-in being created: the badges it earns, in catalog order. What is earned is added to the
     * event's accumulator (new badge ids and the points lines of their awards).
     */
    @Transactional
    List<UUID> evaluateCheckIn(CheckInCreated event) {
        // A check-in with a moderation flag (mocked location, implausible travel) earns no landmark or city badge, now or later;
        // a same-place cooldown check-in stays valid for them (BR-7.4). Without a place the place rules cannot match.
        NonScoringReason reason = event.nonScoringReason();
        boolean placeRulesAllowed = reason != NonScoringReason.MOCKED_LOCATION && reason != NonScoringReason.IMPLAUSIBLE_TRAVEL;
        PlaceInfo place = placeRulesAllowed ? places.find(event.placeId()).orElse(null) : null;
        return run(event.userId(), event.checkInId(), event.createdAt(), place, event.scoringEligible(), event.awards());
    }

    /**
     * BR-5 step 7 and BR-7.7: evaluates the count-based rules of the user once more from the stored check-ins, after another
     * engine granted a badge. Landmark and city badges are not touched (they belong to a check-in at a place). A badge the
     * user already holds is skipped, so calling this again changes nothing.
     *
     * @param sourceCheckInId the check-in being processed, recorded on the badges earned now; may be null
     * @param awards the accumulator of that check-in (new badges and points are added); may be null for a job
     * @return the ids of the badges earned by this call
     */
    @Transactional
    public List<UUID> reevaluate(UUID userId, UUID sourceCheckInId, Instant at, CheckInAwards awards) {
        return run(userId, sourceCheckInId, at, null, true, awards);
    }

    /**
     * Grants the reward badge of a completed challenge (BR-9.4): the badge is recorded, its points are awarded and the
     * {@code BADGE_EARNED} notification is created, once. A badge that is not an ordinary active badge (a monthly winner
     * badge, an inactive one) is not granted.
     *
     * @return the id of the earned-badge record, or empty when the user already holds the badge, the account is gone or the
     *     badge cannot be granted
     */
    @Transactional
    public Optional<UUID> grantReward(UUID userId, UUID badgeId, UUID sourceCheckInId, Instant at, CheckInAwards awards) {
        Optional<BadgeDefinition> badge = repository.find(badgeId).filter(b -> b.active() && !b.isMonthly());
        if (badge.isEmpty() || !pointRepository.lockStats(userId)) {
            return Optional.empty();
        }
        return earn(userId, badge.get(), null, sourceCheckInId, at, true, awards);
    }

    /**
     * Grants the winner badge of {@code rank} for {@code month} (BR-7.5: once per user, badge and month; BR-4.5: 0 points).
     *
     * @param month {@code YYYY-MM}
     * @return the id of the earned-badge record, or empty when the user already holds it, no active badge has this rank or
     *     the account is gone
     */
    @Transactional
    public Optional<UUID> grantMonthlyWinner(UUID userId, int rank, String month, Instant at) {
        Optional<BadgeDefinition> badge = repository.active().stream().filter(BadgeDefinition::isMonthly)
                .filter(b -> b.rule().type() == BadgeRuleType.MONTHLY_RANK && b.rule().rank() == rank).findFirst();
        if (badge.isEmpty() || !pointRepository.lockStats(userId)) {
            return Optional.empty();
        }
        return earn(userId, badge.get(), month, null, at, false, null);
    }

    // ---- evaluation ---------------------------------------------------------------------------

    private List<UUID> run(UUID userId, UUID checkInId, Instant at, PlaceInfo place, boolean countRules,
            CheckInAwards awards) {
        if (!pointRepository.lockStats(userId)) {
            return List.of();
        }
        List<BadgeDefinition> candidates = repository.unearnedRuleBadges(userId);
        BadgeMetrics metrics = new BadgeMetrics(repository, userId, appZone.getId());
        List<UUID> earned = new ArrayList<>();
        for (BadgeDefinition badge : candidates) {
            if (qualifies(badge.rule(), place, countRules, metrics)) {
                earn(userId, badge, null, checkInId, at, true, awards).ifPresent(id -> earned.add(badge.id()));
            }
        }
        return earned;
    }

    private static boolean qualifies(BadgeRule rule, PlaceInfo place, boolean countRules, BadgeMetrics metrics) {
        return switch (rule.type()) {
            case LANDMARK_ZONE -> place != null && GeoDistance.meters(rule.latitude(), rule.longitude(),
                    place.latitude(), place.longitude()) <= rule.radiusMeters();
            case CITY_VISIT -> place != null && inCity(rule, place.countryCode(), place.provinceCode(), place.adminArea());
            case MONTHLY_RANK -> false;
            default -> countRules && metrics.met(rule);
        };
    }

    /** The place lies in the city of the rule: the province in Turkey, the first-level area (case-insensitive) elsewhere. */
    static boolean inCity(BadgeRule rule, String countryCode, String provinceCode, String adminArea) {
        if (!rule.countryCode().equalsIgnoreCase(countryCode)) {
            return false;
        }
        if (rule.provinceCode() != null && !rule.provinceCode().isBlank()) {
            return rule.provinceCode().equals(provinceCode);
        }
        return adminArea != null && rule.adminArea().strip().equalsIgnoreCase(adminArea.strip());
    }

    // ---- earning ------------------------------------------------------------------------------

    /**
     * Records the badge, counts it, awards its points and notifies. The caller holds the user's statistics lock.
     *
     * @return the id of the earned-badge record; empty when the user already holds it
     */
    private Optional<UUID> earn(UUID userId, BadgeDefinition badge, String month, UUID checkInId, Instant at,
            boolean notify, CheckInAwards awards) {
        Instant when = at.truncatedTo(ChronoUnit.MICROS);
        UUID earnedId = UUID.randomUUID();
        if (!repository.insertEarned(earnedId, userId, badge.id(), month, when, checkInId)) {
            return Optional.empty();
        }
        boolean counted = badge.inCollection();
        if (!badge.isMonthly()) {
            // Re-read the badge under a share lock: an administrator may have switched it off or out of the collection since this
            // evaluation read it. The update of the holders' counters (BadgeAdmin) takes the badge row first, so it either has
            // committed (seen here) or waits for this transaction and then counts this row as a holder (DATA_MODEL, "Lock order").
            boolean[] live = repository.lockLiveState(badge.id()).orElse(new boolean[] {false, false});
            if (!live[0]) {
                repository.deleteEarned(earnedId);
                return Optional.empty();
            }
            counted = live[1];
        }
        if (counted) {
            repository.incrementBadgeCount(userId);
        }
        int recorded = ledger.award(userId, badge.pointReason(), PointSourceType.EARNED_BADGE, earnedId.toString(),
                badge.reward(ledger.rules()::amount), when);
        if (awards != null) {
            awards.addPoints(badge.pointReason(), recorded);
            awards.addNewBadge(badge.id());
        }
        if (notify) {
            notifications.createSafely(new NewNotification(userId, NotificationType.BADGE_EARNED, null, null, null,
                    badge.id(), null, null));
        }
        return Optional.of(earnedId);
    }
}
