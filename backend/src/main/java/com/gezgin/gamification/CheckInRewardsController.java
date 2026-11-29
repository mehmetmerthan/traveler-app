package com.gezgin.gamification;

import com.gezgin.checkin.CheckInViews.CheckInResultView;
import com.gezgin.gamification.GamificationViews.BadgeView;
import java.util.List;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/**
 * The reward lists of {@code CheckInResult} (API_CONTRACT section 10). They resolve the ids that the listeners of
 * {@code CheckInCreated} recorded in {@code result.awards()} (see {@code CheckInAwards}) to the summaries, in the language
 * of the request, so a replay shows the same lists. The badges are filled since P5-03; P5-04 replaces the two challenge
 * bodies.
 */
@Controller
class CheckInRewardsController {

    private final BadgeQueries badges;

    CheckInRewardsController(BadgeQueries badges) {
        this.badges = badges;
    }

    /** {@code CheckInResult.newBadges}: the badges this check-in earned, in catalog order; a replay shows the same ones. */
    @SchemaMapping(typeName = "CheckInResult", field = "newBadges")
    List<BadgeView> newBadges(CheckInResultView result) {
        return badges.summaries(result.awards().newBadgeIds());
    }

    /** {@code CheckInResult.completedChallenges}: empty until P5-04. */
    @SchemaMapping(typeName = "CheckInResult", field = "completedChallenges")
    List<Object> completedChallenges(CheckInResultView result) {
        return List.of();
    }

    /** {@code CheckInResult.challengeProgress}: empty until P5-04. */
    @SchemaMapping(typeName = "CheckInResult", field = "challengeProgress")
    List<Object> challengeProgress(CheckInResultView result) {
        return List.of();
    }
}
