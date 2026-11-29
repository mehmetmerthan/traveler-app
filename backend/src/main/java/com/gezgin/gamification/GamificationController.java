package com.gezgin.gamification;

import com.gezgin.common.error.NotImplementedException;
import com.gezgin.common.security.CurrentUser;
import com.gezgin.gamification.GamificationViews.BadgeCollectionView;
import com.gezgin.gamification.GamificationViews.BadgeDetailView;
import com.gezgin.gamification.GamificationViews.ChallengeConnectionView;
import com.gezgin.gamification.GamificationViews.ChallengeSection;
import com.gezgin.gamification.GamificationViews.LeaderboardAudience;
import com.gezgin.gamification.GamificationViews.LeaderboardConnectionView;
import com.gezgin.gamification.GamificationViews.LeaderboardPeriod;
import com.gezgin.gamification.GamificationViews.PointTransactionConnectionView;
import com.gezgin.gamification.GamificationViews.UserStatisticsView;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * Stub resolvers of the Phase 5 operations (API_CONTRACT section 10, "Gamification"). All of them are authenticated
 * (deny by default, so an anonymous call is UNAUTHENTICATED before a resolver runs) and answer NOT_IMPLEMENTED until
 * their task replaces the body: {@code pointHistory} P5-02, {@code badgeCollection} and {@code badge} P5-03 and {@code challenges} P5-04 and {@code leaderboard} P5-05 (done),
 * {@code userStatistics} P5-06. The task that makes one real also
 * moves it out of the NOT_IMPLEMENTED list of {@code PrivacyEnumerationIT} and adds its probe.
 */
@Controller
class GamificationController {

    private final PointHistoryService pointHistory;
    private final BadgeQueries badges;
    private final ChallengeQueries challenges;
    private final LeaderboardService leaderboards;

    GamificationController(PointHistoryService pointHistory, BadgeQueries badges, ChallengeQueries challenges,
            LeaderboardService leaderboards) {
        this.leaderboards = leaderboards;
        this.pointHistory = pointHistory;
        this.badges = badges;
        this.challenges = challenges;
    }

    @QueryMapping
    BadgeCollectionView badgeCollection(@Argument String userId) {
        return badges.collection(CurrentUser.require().userId(), userId);
    }

    @QueryMapping
    BadgeDetailView badge(@Argument String id, @Argument String userId, @Argument String month) {
        return badges.detail(CurrentUser.require().userId(), id, userId, month);
    }

    @QueryMapping
    ChallengeConnectionView challenges(@Argument ChallengeSection section, @Argument Integer first,
            @Argument String after) {
        return challenges.list(CurrentUser.require().userId(), section, first, after);
    }

    @QueryMapping
    LeaderboardConnectionView leaderboard(@Argument LeaderboardAudience audience, @Argument LeaderboardPeriod period,
            @Argument Integer first, @Argument String after, graphql.schema.DataFetchingEnvironment env) {
        // The schema declares "first = 20", so the argument always has a value; BR-2 leaderboard.pageSize is the default of this query,
        // so a page size the client did not send (neither literally nor through a supplied variable) is passed as null.
        return leaderboards.leaderboard(CurrentUser.require().userId(), audience, period, sent(env, "first") ? first : null, after);
    }

    /** Whether the client sent the argument: written in the document, or a variable that was given a value. */
    private static boolean sent(graphql.schema.DataFetchingEnvironment env, String name) {
        return env.getField().getArguments().stream().filter(a -> a.getName().equals(name)).findFirst().map(a ->
                !(a.getValue() instanceof graphql.language.VariableReference ref) || env.getVariables().containsKey(ref.getName()))
                .orElse(false);
    }

    @QueryMapping
    UserStatisticsView userStatistics(@Argument String userId) {
        throw new NotImplementedException("userStatistics");
    }

    @QueryMapping
    PointTransactionConnectionView pointHistory(@Argument Integer first, @Argument String after) {
        return pointHistory.page(CurrentUser.require().userId(), first, after);
    }
}
