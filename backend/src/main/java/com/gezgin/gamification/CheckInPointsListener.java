package com.gezgin.gamification;

import com.gezgin.checkin.CheckInAwards;
import com.gezgin.checkin.CheckInCreated;
import com.gezgin.checkin.CheckInDeleted;
import com.gezgin.checkin.PointReason;
import java.time.Instant;
import java.util.Map;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * BR-5 step 4 and BR-6.3: the points of a check-in. A plain synchronous listener, so everything it writes joins the
 * transaction of the check-in or of its deletion and an exception rolls the whole operation back (D-060). It runs before
 * the badge and challenge listeners ({@link GamificationOrder}), whose awards come after the check-in's own.
 */
@Component
class CheckInPointsListener {

    private final PointLedger ledger;
    private final PointRules rules;

    CheckInPointsListener(PointLedger ledger, PointRules rules) {
        this.ledger = ledger;
        this.rules = rules;
    }

    /**
     * BR-4.4: only a scoring-eligible check-in earns points (BR-1.5). The first-visit flags come from the event: a
     * non-scoring first visit is still the first visit, so a later scoring check-in does not earn the bonus (literal BR-4.4).
     * What was recorded (and only that) is added to the accumulator, so the result and its replay show the same lines.
     */
    @EventListener
    @Order(GamificationOrder.POINTS)
    void onCreated(CheckInCreated event) {
        if (!event.scoringEligible()) {
            return;
        }
        Map<PointReason, Integer> amounts = rules.all();
        CheckInAwards awards = event.awards();
        String checkIn = event.checkInId().toString();

        award(event, awards, PointReason.CHECKIN_BASE, PointSourceType.CHECKIN, checkIn, amounts);
        if (event.photoCount() >= 1) {
            award(event, awards, PointReason.CHECKIN_WITH_PHOTO, PointSourceType.CHECKIN, checkIn, amounts);
        }
        if (event.firstVisitToPlace()) {
            first(event, awards, PointReason.FIRST_VISIT_PLACE, event.placeId().toString(), amounts);
        }
        if (event.firstVisitToCity() && event.cityKey() != null) {
            first(event, awards, PointReason.FIRST_VISIT_CITY, event.cityKey(), amounts);
        }
        if (event.firstVisitToCountry() && event.countryCode() != null) {
            first(event, awards, PointReason.FIRST_VISIT_COUNTRY, event.countryCode(), amounts);
        }
    }

    private void award(CheckInCreated event, CheckInAwards awards, PointReason reason, PointSourceType type,
            String sourceId, Map<PointReason, Integer> amounts) {
        int recorded = ledger.award(event.userId(), reason, type, sourceId, amount(amounts, reason), event.createdAt());
        awards.addPoints(reason, recorded);
    }

    private void first(CheckInCreated event, CheckInAwards awards, PointReason reason, String key,
            Map<PointReason, Integer> amounts) {
        awards.addPoints(reason,
                ledger.awardFirstVisit(event.userId(), reason, key, amount(amounts, reason), event.createdAt()));
    }

    private static int amount(Map<PointReason, Integer> amounts, PointReason reason) {
        Integer amount = amounts.get(reason);
        if (amount == null) {
            throw new IllegalStateException("No point rule " + reason);
        }
        return amount;
    }

    /**
     * BR-6.3: takes back the check-in's own awards, then the first-visit bonuses whose place, city or country no longer has
     * a check-in of the user. The deletion time is the time of the reversal rows; the month of an award decides whether the
     * monthly total changes (BR-6.4). Badges and challenge rewards stay (BR-6.5, BR-6.6).
     */
    @EventListener
    @Order(GamificationOrder.POINTS)
    void onDeleted(CheckInDeleted event) {
        Instant at = ledger.now();
        ledger.reverseCheckIn(event.userId(), event.checkInId(), at);
        if (event.placeNoLongerVisited()) {
            ledger.reverseFirstVisit(event.userId(), PointReason.FIRST_VISIT_PLACE, event.placeId().toString(), at);
        }
        if (event.cityNoLongerVisited() && event.cityKey() != null) {
            ledger.reverseFirstVisit(event.userId(), PointReason.FIRST_VISIT_CITY, event.cityKey(), at);
        }
        if (event.countryNoLongerVisited() && event.countryCode() != null) {
            ledger.reverseFirstVisit(event.userId(), PointReason.FIRST_VISIT_COUNTRY, event.countryCode(), at);
        }
    }
}
