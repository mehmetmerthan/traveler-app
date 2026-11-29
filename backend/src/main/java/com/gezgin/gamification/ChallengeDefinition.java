package com.gezgin.gamification;

import com.gezgin.common.i18n.Language;
import java.time.Instant;
import java.util.UUID;

/**
 * One challenge instance (BR-9.1) with the snapshot of its rule and reward. The window is {@code [startsAt, endsAt)}: a
 * check-in created at {@code endsAt} already belongs to the next period.
 *
 * @param periodKey the app-timezone month {@code YYYY-MM} of a monthly instance, null for a one-off one
 * @param rewardPoints the points of BR-4.6
 * @param rewardBadgeId the badge granted on completion, null for none
 */
record ChallengeDefinition(
        UUID id,
        UUID templateId,
        String periodKey,
        String titleTr,
        String titleEn,
        ChallengeRule rule,
        int rewardPoints,
        UUID rewardBadgeId,
        Instant startsAt,
        Instant endsAt) {

    String title(Language language) {
        return language == Language.EN ? titleEn : titleTr;
    }

    /** Whether the instant lies in the window. */
    boolean contains(Instant at) {
        return !at.isBefore(startsAt) && at.isBefore(endsAt);
    }
}
