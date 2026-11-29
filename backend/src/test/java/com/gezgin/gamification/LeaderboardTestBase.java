package com.gezgin.gamification;

import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.IntegrationTestBase;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Helpers of the leaderboard and monthly close tests: accounts with points arranged directly, and the leaderboard query. */
abstract class LeaderboardTestBase extends IntegrationTestBase {

    static final Instant JANUARY = Instant.parse("2026-01-15T10:00:00Z");

    static final String ENTRY = "edges { cursor node { rank points user { id username isPrivate isContentHidden } specialBadge"
            + " { isEarned month badge { code name rewardPoints } progress { current target } } } }"
            + " pageInfo { hasNextPage endCursor } viewer { isRanked rank points specialBadge { month badge { code } } }"
            + " audience period month";

    /** A token that is valid at the controlled clock (the clock moves in several tests). */
    protected String token(TestUser user) {
        return signedToken(TEST_TOKEN_SECRET, "gezgin", user.id(), user.sessionId(), "USER", clock.instant().plus(Duration.ofMinutes(15)));
    }

    protected GraphQlResponse board(TestUser viewer, String audience, String period) {
        return board(viewer, audience, period, null, null);
    }

    protected GraphQlResponse board(TestUser viewer, String audience, String period, Integer first, String after) {
        String args = "audience: " + audience + ", period: " + period + (first == null ? "" : ", first: " + first)
                + (after == null ? "" : ", after: \"" + after + "\"");
        return graphql("{ leaderboard(" + args + ") { " + ENTRY + " } }", token(viewer));
    }

    /** The usernames of the page in order. */
    protected List<String> names(GraphQlResponse response) {
        return response.path("$.data.leaderboard.edges[*].node.user.username");
    }

    protected List<Integer> ranks(GraphQlResponse response) {
        return response.path("$.data.leaderboard.edges[*].node.rank");
    }

    protected String username(TestUser user) {
        return jdbc.queryForObject("SELECT username FROM user_account WHERE id = ?", String.class, user.id());
    }

    /** Arranges the monthly points of a user for a month (the row the engine would have written). */
    protected void month(TestUser user, String month, int points, Instant changedAt) {
        jdbc.update("""
                INSERT INTO user_monthly_points (user_id, month, points, last_changed_at) VALUES (?, ?, ?, ?)
                ON CONFLICT (user_id, month) DO UPDATE SET points = EXCLUDED.points, last_changed_at = EXCLUDED.last_changed_at
                """, user.id(), month, points, Timestamp.from(changedAt));
    }

    /** Arranges the total points of a user. */
    protected void total(TestUser user, int points, Instant changedAt) {
        jdbc.update("UPDATE user_stats SET total_points = ?, points_last_changed_at = ? WHERE user_id = ?", points,
                Timestamp.from(changedAt), user.id());
    }

    /** A user with the same points this month and in total at the same time. */
    protected TestUser scorer(int points, Instant at) {
        TestUser user = createSignedInUser();
        month(user, "2026-01", points, at);
        total(user, points, at);
        return user;
    }

    protected void follow(TestUser follower, TestUser followee) {
        jdbc.update("INSERT INTO user_follow (follower_id, followee_id, created_at) VALUES (?, ?, now())", follower.id(),
                followee.id());
    }

    protected void block(TestUser blocker, TestUser blocked) {
        jdbc.update("INSERT INTO user_block (blocker_id, blocked_id, created_at) VALUES (?, ?, now())", blocker.id(),
                blocked.id());
    }

    protected void makePrivate(TestUser user) {
        jdbc.update("UPDATE user_profile SET is_private = true WHERE user_id = ?", user.id());
    }

    protected void suspend(TestUser user) {
        jdbc.update("UPDATE user_account SET suspended_at = now() WHERE id = ?", user.id());
    }

    /** Gives the user a monthly winner badge (the row the close would have written). */
    protected void winnerBadge(TestUser user, String code, String month, Instant earnedAt) {
        jdbc.update("INSERT INTO earned_badge (id, user_id, badge_id, month, earned_at) SELECT ?, ?, id, ?, ? FROM badge"
                + " WHERE code = ?", UUID.randomUUID(), user.id(), month, Timestamp.from(earnedAt), code);
    }

    protected static List<String> sortedByIdText(List<TestUser> users) {
        List<TestUser> copy = new ArrayList<>(users);
        copy.sort((a, b) -> a.id().toString().compareTo(b.id().toString()));
        return copy.stream().map(u -> u.id().toString()).toList();
    }
}
