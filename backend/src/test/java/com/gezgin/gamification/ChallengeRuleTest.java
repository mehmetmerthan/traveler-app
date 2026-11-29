package com.gezgin.gamification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gezgin.gamification.GamificationViews.ChallengeRuleType;
import com.gezgin.gamification.GamificationViews.ChallengeUnit;
import com.gezgin.place.PlaceCategoryCode;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The parsing of challenge rules (BR-9.1: rules are data) and the consecutive-days measure (BR-9.3, CHL-5). */
class ChallengeRuleTest {

    @Test
    void anHourWindowThatWrapsMidnightIsRecognized() {
        ChallengeRule night = ChallengeRule.parse(ChallengeRuleType.CHECKINS_IN_HOURS, 3, "{\"fromHour\": 21, \"toHour\": 6}");
        ChallengeRule day = ChallengeRule.parse(ChallengeRuleType.CHECKINS_IN_HOURS, 5, "{\"fromHour\": 6, \"toHour\": 18}");

        assertThat(night.wrapsMidnight()).isTrue();
        assertThat(night.target()).isEqualTo(3);
        assertThat(night.unit()).isEqualTo(ChallengeUnit.CHECKINS);
        assertThat(day.wrapsMidnight()).isFalse();
    }

    @Test
    void categoriesAreParsedAndUnitsFollowTheType() {
        ChallengeRule rule = ChallengeRule.parse(ChallengeRuleType.CATEGORY_DISTINCT_PLACES, 5,
                "{\"categories\": [\"HISTORIC_SITE\", \"MONUMENT\", \"MONUMENT\"]}");

        assertThat(rule.categories()).containsExactly(PlaceCategoryCode.HISTORIC_SITE, PlaceCategoryCode.MONUMENT);
        assertThat(rule.unit()).isEqualTo(ChallengeUnit.PLACES);
        assertThat(ChallengeRule.parse(ChallengeRuleType.CONSECUTIVE_DAYS, 3, "{}").unit()).isEqualTo(ChallengeUnit.DAYS);
        assertThat(ChallengeRule.parse(ChallengeRuleType.BADGES_EARNED, 3, null).unit()).isEqualTo(ChallengeUnit.BADGES);
        assertThat(ChallengeRule.parse(ChallengeRuleType.NEW_CITIES, 2, "").unit()).isEqualTo(ChallengeUnit.CITIES);
    }

    @Test
    void invalidParametersAreRejected() {
        assertThatThrownBy(() -> ChallengeRule.parse(ChallengeRuleType.CHECKINS_IN_HOURS, 3, "{}"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ChallengeRule.parse(ChallengeRuleType.CHECKINS_IN_HOURS, 3, "{\"fromHour\": 6, \"toHour\": 6}"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ChallengeRule.parse(ChallengeRuleType.CHECKINS_IN_HOURS, 3, "{\"fromHour\": 24, \"toHour\": 6}"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ChallengeRule.parse(ChallengeRuleType.CATEGORY_DISTINCT_PLACES, 3, "{\"categories\": []}"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ChallengeRule.parse(ChallengeRuleType.CATEGORY_DISTINCT_PLACES, 3, "{\"categories\": [\"NOPE\"]}"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ChallengeRule.parse(ChallengeRuleType.TOTAL_CHECKINS, 0, "{}"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ChallengeRule.parse(ChallengeRuleType.TOTAL_CHECKINS, 3, "{\"fromHour\": 1}"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ChallengeRule.parse(ChallengeRuleType.TOTAL_CHECKINS, 3, "{\"typo\": 1}"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ChallengeRule.parse(ChallengeRuleType.TOTAL_CHECKINS, 3, "not json"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theLongestRunOfConsecutiveDaysIsMeasuredOnDistinctDays() {
        LocalDate d = LocalDate.of(2026, 1, 28);

        assertThat(ChallengeMetrics.longestRun(List.of())).isZero();
        assertThat(ChallengeMetrics.longestRun(List.of(d))).isEqualTo(1);
        assertThat(ChallengeMetrics.longestRun(List.of(d, d.plusDays(1), d.plusDays(2)))).isEqualTo(3);
        // A month boundary does not break a run, a gap does, and the best run wins over a later shorter one.
        assertThat(ChallengeMetrics.longestRun(List.of(d, d.plusDays(1), d.plusDays(2), d.plusDays(3), d.plusDays(4),
                d.plusDays(6), d.plusDays(7)))).isEqualTo(5);
        assertThat(ChallengeMetrics.longestRun(List.of(d, d.plusDays(2), d.plusDays(4)))).isEqualTo(1);
    }
}
