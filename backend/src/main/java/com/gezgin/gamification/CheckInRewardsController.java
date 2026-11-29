package com.gezgin.gamification;

import com.gezgin.checkin.CheckInViews.CheckInResultView;
import com.gezgin.common.security.CurrentUser;
import com.gezgin.gamification.GamificationViews.BadgeView;
import com.gezgin.gamification.GamificationViews.ChallengeView;
import java.util.List;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/**
 * The reward lists of {@code CheckInResult} (API_CONTRACT section 10). They resolve the ids that the listeners of
 * {@code CheckInCreated} recorded in {@code result.awards()} (see {@code CheckInAwards}) to the summaries, in the language
 * of the request, so a replay shows the same lists. The result of a check-in is always the viewer's own, so the challenge
 * lists are the viewer's own progress.
 */
@Controller
class CheckInRewardsController {

    private final BadgeQueries badges;
    private final ChallengeQueries challenges;

    CheckInRewardsController(BadgeQueries badges, ChallengeQueries challenges) {
        this.badges = badges;
        this.challenges = challenges;
    }

    /** {@code CheckInResult.newBadges}: the badges this check-in earned, in catalog order; a replay shows the same ones. */
    @SchemaMapping(typeName = "CheckInResult", field = "newBadges")
    List<BadgeView> newBadges(CheckInResultView result) {
        return badges.summaries(result.awards().newBadgeIds());
    }

    /** {@code CheckInResult.completedChallenges}: the challenges this check-in completed, in the order they were completed. */
    @SchemaMapping(typeName = "CheckInResult", field = "completedChallenges")
    List<ChallengeView> completedChallenges(CheckInResultView result) {
        return challenges.completed(CurrentUser.require().userId(), result.awards().completedChallengeIds());
    }

    /** {@code CheckInResult.challengeProgress}: the active challenges whose progress this check-in changed, as it was then. */
    @SchemaMapping(typeName = "CheckInResult", field = "challengeProgress")
    List<ChallengeView> challengeProgress(CheckInResultView result) {
        return challenges.progress(CurrentUser.require().userId(), result.awards().challengeProgress(),
                result.awards().completedChallengeIds());
    }
}
