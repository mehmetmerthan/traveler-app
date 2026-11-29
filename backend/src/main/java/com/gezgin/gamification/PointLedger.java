package com.gezgin.gamification;

import com.gezgin.checkin.PointReason;
import com.gezgin.gamification.PointRepository.Award;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The points ledger (BR-4): the one place that writes {@code point_transaction}, {@code user_stats.total_points} and
 * {@code user_monthly_points}, all in the caller's transaction (BR-4.7, BR-22.3). There is no other way to change points
 * (BR-4.9): no mutation, no admin operation, only the awards below.
 *
 * <p><b>The API of the badge and challenge engines (P5-03, P5-04).</b> {@link #award} is idempotent by the key
 * {@code (user, reason, source type, source id)} (BR-4.3, a database constraint): a repeat returns 0 and changes nothing.
 * It joins the caller's transaction, so the check-in listeners and jobs use it alike. Badge points: reason
 * {@code BADGE_STANDARD} or {@code BADGE_SPECIAL}, source {@code EARNED_BADGE} with the earned-badge id, amount the badge's
 * {@code rewardPoints} (default {@link PointRules#amount} of the tier reason; hometown and monthly winner badges award 0, a
 * no-op). Challenge points: reason {@code CHALLENGE_COMPLETED}, source {@code USER_CHALLENGE} with the challenge id, amount
 * the challenge's {@code rewardPoints}. When called for the check-in being created, add the returned amount to
 * {@code CheckInCreated.awards()} so the result and its replay show it.
 *
 * <p><b>First-visit bonuses and re-earning.</b> The pair sources (place, city, country) have no row of their own, and the
 * bonus may be earned again after a reversal (BR-6.3: "a later check-in can earn these bonuses again"), which a fixed key
 * would forbid. The source id is therefore {@code <generation>:<key>}: generation 1 for the first award of the pair, 2 after
 * its reversal, and so on. A new generation is created only when the latest one is reversed, under the user's lock, so a
 * pair never holds two live awards, and two racing requests compute the same generation and meet the unique constraint.
 * City keys are lower-cased and country codes upper-cased in the source id (D-060).
 *
 * <p><b>Months.</b> A row's {@code month} is the app-timezone month of its creation (BR-1.2). An award adds to that month's
 * total. A reversal always reduces the total, and reduces the monthly total of the <em>original</em> award's month only
 * while that month is not finalized (a row in {@code monthly_close}, BR-6.4); {@code affects_month} records which monthly
 * row a ledger row changed (null for a reversal of a finalized month), so the totals can be re-derived from the ledger.
 *
 * <p><b>Late awards.</b> An award whose month already has a {@code monthly_close} row is recorded in the ledger and the total (the user earned
 * it) but changes no monthly row, so it is not in the frozen ranking ('affects_month' stays null, like the reversal of a finalized month).
 * Every award takes the shared month gate first, so a monthly close waits for it and ranks its result (DATA_MODEL section 10,
 * "Leaderboards and the monthly close").
 */
@Service
public class PointLedger {

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyy-MM", Locale.ROOT);
    private static final int MAX_SOURCE_ID = 200;

    private final PointRepository repository;
    private final PointRules rules;
    private final Clock clock;
    private final ZoneId appZone;

    PointLedger(PointRepository repository, PointRules rules, Clock clock, ZoneId appZoneId) {
        this.repository = repository;
        this.rules = rules;
        this.clock = clock;
        this.appZone = appZoneId;
    }

    /** The rules table, for callers that need a default amount (badge tiers, BR-4.5). */
    public PointRules rules() {
        return rules;
    }

    /** The month {@code YYYY-MM} of an instant in the app timezone (BR-1.2). */
    public String monthOf(Instant instant) {
        return MONTH.format(instant.atZone(appZone));
    }

    /** The current time of the injected clock, in whole microseconds (the precision of the ledger columns). */
    Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    /** {@link #award(UUID, PointReason, PointSourceType, String, int, Instant)} at the time of the injected clock. */
    @Transactional
    public int award(UUID userId, PointReason reason, PointSourceType sourceType, String sourceId, int amount) {
        // Lock first, then read the clock: a request that queued behind another one must not stamp an earlier time (BR-10.4).
        if (amount > 0) {
            repository.lockStats(userId);
        }
        return award(userId, reason, sourceType, sourceId, amount, clock.instant());
    }

    /**
     * Awards {@code amount} points once for the source. Runs in the caller's transaction (or its own when there is none).
     *
     * @param amount positive; 0 is a no-op (a badge worth no points, BR-4.5); negative is illegal (reversals are made by
     *     the check-in deletion only)
     * @param at the time of the award; its month is the row's month
     * @return the points actually recorded: {@code amount}, or 0 when it was a no-op, the source had been awarded before
     *     (BR-4.3) or the account no longer exists
     * @throws IllegalArgumentException for a negative amount, {@code REVERSAL}, a pair source (place, city, country: only the first-visit path may use them), a blank or too long source id
     */
    @Transactional
    public int award(UUID userId, PointReason reason, PointSourceType sourceType, String sourceId, int amount,
            Instant at) {
        if (reason == PointReason.REVERSAL || amount < 0 || sourceType == PointSourceType.REVERSAL
                || sourceType == PointSourceType.PLACE || sourceType == PointSourceType.CITY
                || sourceType == PointSourceType.COUNTRY) {
            throw new IllegalArgumentException("Points are awarded with a positive amount and a real reason");
        }
        if (sourceId == null || sourceId.isBlank() || sourceId.length() > MAX_SOURCE_ID) {
            throw new IllegalArgumentException("A point source id is 1 to " + MAX_SOURCE_ID + " characters");
        }
        if (amount == 0) {
            return 0;
        }
        if (!repository.lockStats(userId)) {
            return 0;
        }
        return insertAward(userId, reason, sourceType, sourceId, amount, at.truncatedTo(ChronoUnit.MICROS));
    }

    private int insertAward(UUID userId, PointReason reason, PointSourceType sourceType, String sourceId, int amount,
            Instant at) {
        String month = monthOf(at);
        // The month gate (waits for a monthly close of this month in flight, which holds it exclusively) and then a fresh look at the
        // marker: a month whose close has committed is frozen (BR-6.4), so a late award is still recorded and counted in the total (BR-4.7)
        // but changes no monthly row (affects_month stays NULL, like the reversal of a finalized month) and is not in the frozen ranking.
        // A close that has not started waits for this transaction and then reads the row this award writes (DATA_MODEL section 10).
        repository.lockMonthGate(month);
        boolean open = !repository.isClosed(month);
        if (!repository.insert(UUID.randomUUID(), userId, amount, reason, sourceType, sourceId, month, open ? month : null, null,
                at)) {
            return 0;
        }
        repository.addToTotal(userId, amount, at);
        if (open) {
            repository.addToMonth(userId, month, amount, at);
        }
        return amount;
    }

    // ---- first visits (BR-4.4, BR-6.3) -------------------------------------------------------------

    /**
     * Awards a first-visit bonus for the pair (user, {@code key}) unless the latest award of the pair is still live.
     * {@code key} is a place id, a city key or a country code, normalized here.
     *
     * @return the points recorded, 0 for a no-op or a pair that already holds a live award
     */
    @Transactional
    int awardFirstVisit(UUID userId, PointReason reason, String key, int amount, Instant at) {
        PointSourceType type = pairType(reason);
        String normalized = normalize(type, key);
        if (amount <= 0 || !repository.lockStats(userId)) {
            return 0;
        }
        Optional<Award> latest = repository.latestPairAward(userId, reason, type, normalized);
        if (latest.isPresent() && !latest.get().reversed()) {
            return 0;
        }
        int generation = latest.map(a -> generationOf(a.sourceId()) + 1).orElse(1);
        return insertAward(userId, reason, type, generation + ":" + normalized, amount, at.truncatedTo(ChronoUnit.MICROS));
    }

    /** Reverses the live first-visit award of the pair, if there is one (BR-6.3). */
    @Transactional
    void reverseFirstVisit(UUID userId, PointReason reason, String key, Instant at) {
        PointSourceType type = pairType(reason);
        if (!repository.lockStats(userId)) {
            return;
        }
        repository.latestPairAward(userId, reason, type, normalize(type, key)).filter(a -> !a.reversed())
                .ifPresent(award -> reverse(userId, award, at.truncatedTo(ChronoUnit.MICROS)));
    }

    /** Reverses every live award whose source is the check-in (BR-6.3: base and photo points). */
    @Transactional
    void reverseCheckIn(UUID userId, UUID checkInId, Instant at) {
        if (!repository.lockStats(userId)) {
            return;
        }
        repository.liveAwardsOfCheckIn(userId, checkInId)
                .forEach(award -> reverse(userId, award, at.truncatedTo(ChronoUnit.MICROS)));
    }

    /**
     * One negative {@code REVERSAL} row for {@code original}. The total always drops; the monthly total of the original's
     * month drops only when that month is not finalized (BR-6.4).
     */
    private void reverse(UUID userId, Award original, Instant at) {
        // Lock the monthly row first, then ask (a separate statement, so it sees a close that committed while we waited)
        // whether the month is finalized (BR-6.4). A close locks the same rows after inserting its marker, so one of the two
        // waits for the other: close first, we see it; reversal first, the close reads the reduced value.
        boolean monthly = repository.lockMonth(userId, original.month()) && !repository.isClosed(original.month());
        if (monthly) {
            repository.reduceMonth(userId, original.month(), original.amount(), at);
        }
        boolean inserted = repository.insert(UUID.randomUUID(), userId, -original.amount(), PointReason.REVERSAL,
                PointSourceType.REVERSAL, original.id().toString(), monthOf(at), monthly ? original.month() : null,
                original.id(), at);
        if (!inserted) {
            // The statistics row is locked and the award was read as live, so this cannot happen; roll back rather than guess.
            throw new IllegalStateException("A point transaction was reversed twice");
        }
        repository.addToTotal(userId, -original.amount(), at);
    }

    private static PointSourceType pairType(PointReason reason) {
        return switch (reason) {
            case FIRST_VISIT_PLACE -> PointSourceType.PLACE;
            case FIRST_VISIT_CITY -> PointSourceType.CITY;
            case FIRST_VISIT_COUNTRY -> PointSourceType.COUNTRY;
            default -> throw new IllegalArgumentException(reason + " is not a first-visit reason");
        };
    }

    private static String normalize(PointSourceType type, String key) {
        String stripped = key.strip();
        return switch (type) {
            case CITY -> stripped.toLowerCase(Locale.ROOT);
            case COUNTRY -> stripped.toUpperCase(Locale.ROOT);
            default -> stripped;
        };
    }

    private static int generationOf(String sourceId) {
        return Integer.parseInt(sourceId.substring(0, sourceId.indexOf(':')));
    }
}
