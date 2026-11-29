package com.gezgin.gamification;

import com.gezgin.checkin.PointReason;
import com.gezgin.common.i18n.Language;
import com.gezgin.gamification.GamificationViews.BadgeGroup;
import com.gezgin.gamification.GamificationViews.BadgeTier;
import java.util.UUID;

/**
 * One row of {@code badge}: the definition of a badge (BR-7.1) with its parsed rule. Texts are kept in both languages and
 * chosen when a view is built.
 *
 * @param rewardPoints the stored override; null means the default of the tier (BR-4.5)
 * @param monthNameTr the pattern of a monthly winner badge earned for a month, with {@code {month}}; null for other badges
 */
record BadgeDefinition(
        UUID id,
        String code,
        BadgeGroup group,
        BadgeTier tier,
        BadgeRule rule,
        Integer rewardPoints,
        String artworkKey,
        boolean inCollection,
        boolean active,
        int sortOrder,
        String nameTr,
        String nameEn,
        String monthNameTr,
        String monthNameEn,
        String descriptionTr,
        String descriptionEn) {

    /** The point reason of the badge's award (BR-4.5): the tier decides it. */
    PointReason pointReason() {
        return tier == BadgeTier.SPECIAL ? PointReason.BADGE_SPECIAL : PointReason.BADGE_STANDARD;
    }

    String name(Language language) {
        return language == Language.EN ? nameEn : nameTr;
    }

    String monthNamePattern(Language language) {
        return language == Language.EN ? monthNameEn : monthNameTr;
    }

    String description(Language language) {
        return language == Language.EN ? descriptionEn : descriptionTr;
    }

    /**
     * The points the badge awards (BR-4.5): its own number when it has one, else the default of its tier; a monthly winner
     * badge awards 0.
     *
     * @param tierAmount the default amount of a tier reason ({@code BADGE_STANDARD}, {@code BADGE_SPECIAL}), from {@code point_rule}
     */
    int reward(java.util.function.ToIntFunction<PointReason> tierAmount) {
        if (group == BadgeGroup.MONTHLY) {
            return 0;
        }
        return rewardPoints != null ? rewardPoints : tierAmount.applyAsInt(pointReason());
    }

    boolean isMonthly() {
        return group == BadgeGroup.MONTHLY;
    }
}
