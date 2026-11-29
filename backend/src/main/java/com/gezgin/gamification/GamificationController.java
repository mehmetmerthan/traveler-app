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
 * their task replaces the body: {@code pointHistory} P5-02 (done), {@code badgeCollection} and {@code badge} P5-03,
 * {@code challenges} P5-04, {@code leaderboard} P5-05, {@code userStatistics} P5-06. The task that makes one real also
 * moves it out of the NOT_IMPLEMENTED list of {@code PrivacyEnumerationIT} and adds its probe.
 */
@Controller
class GamificationController {

    private final PointHistoryService pointHistory;

    GamificationController(PointHistoryService pointHistory) {
        this.pointHistory = pointHistory;
    }

    @QueryMapping
    BadgeCollectionView badgeCollection(@Argument String userId) {
        throw new NotImplementedException("badgeCollection");
    }

    @QueryMapping
    BadgeDetailView badge(@Argument String id, @Argument String userId, @Argument String month) {
        throw new NotImplementedException("badge");
    }

    @QueryMapping
    ChallengeConnectionView challenges(@Argument ChallengeSection section, @Argument Integer first,
            @Argument String after) {
        throw new NotImplementedException("challenges");
    }

    @QueryMapping
    LeaderboardConnectionView leaderboard(@Argument LeaderboardAudience audience, @Argument LeaderboardPeriod period,
            @Argument Integer first, @Argument String after) {
        throw new NotImplementedException("leaderboard");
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
