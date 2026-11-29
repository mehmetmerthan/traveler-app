package com.gezgin.gamification;

import com.gezgin.checkin.CheckInViews.CheckInResultView;
import java.util.List;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/**
 * The reward lists of {@code CheckInResult} (API_CONTRACT section 10). Before Phase 5 nothing is awarded, which the
 * contract defines as empty lists, not an error. P5-03 and P5-04 replace the bodies: they resolve the ids that the listeners
 * of {@code CheckInCreated} recorded in {@code result.awards()} (see {@code CheckInAwards}) to the summaries, in the language
 * of the request, so a replay shows the same lists.
 */
@Controller
class CheckInRewardsController {

    /** {@code CheckInResult.newBadges}: empty until P5-03. */
    @SchemaMapping(typeName = "CheckInResult", field = "newBadges")
    List<Object> newBadges(CheckInResultView result) {
        return List.of();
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
