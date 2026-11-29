package com.gezgin.social;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.StatementCounting;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

/**
 * P6-02 MINOR-6: the resolvers that read per row of a page are batched, so a page of N rows costs a constant number of
 * statements (TESTING section 7). {@code User.socialLinks} and {@code Notification.challenge}; the reward lists of
 * {@code CheckInResult} are not per row (the type only answers {@code createCheckIn}, one result per request), so they were
 * left as they are.
 *
 * <p>Complexity is deliberately not weighted by {@code first}: the complexity limit (500) bounds the number of fields of
 * a document, the page size is capped at 50 by every list, and with batching the cost of a page no longer grows per row, so
 * a weight would only reject legitimate pages (a page of 50 users with ten fields each would exceed the budget).
 */
@Import(StatementCounting.Config.class)
class BatchedResolversIT extends SocialTestBase {

    private static final String FOLLOWERS = """
            query($id: ID!, $first: Int) { followers(userId: $id, first: $first) {
              edges { node { id socialLinks { platform url } } } } }""";

    private int statements() {
        return StatementCounting.STATEMENTS.getAndSet(0);
    }

    private void link(TestUser user, String platform, String url) {
        jdbc.update("INSERT INTO social_link (id, user_id, platform, url) VALUES (?, ?, ?, ?)", UUID.randomUUID(),
                user.id(), platform, url);
    }

    private TestUser ownerWithFollowers(int followers) {
        TestUser owner = createSignedInUser();
        for (int i = 0; i < followers; i++) {
            TestUser follower = createSignedInUser();
            arrangeFollow(follower, owner);
            link(follower, "WEBSITE", "https://example.com/" + follower.id());
            if (i % 2 == 0) {
                link(follower, "INSTAGRAM", "https://instagram.com/" + follower.id());
            }
        }
        return owner;
    }

    @Test
    void socialLinksOfAPageOfUsersAreReadWithAConstantNumberOfStatements_MINOR6() {
        TestUser small = ownerWithFollowers(2);
        TestUser big = ownerWithFollowers(24);
        TestUser viewer = createSignedInUser();

        GraphQlResponse warm = graphql(FOLLOWERS, Map.of("id", small.id().toString(), "first", 50), token(viewer));
        assertThat(warm.value("$.errors")).as(warm.body()).isNull();
        statements();
        GraphQlResponse smallPage = graphql(FOLLOWERS, Map.of("id", small.id().toString(), "first", 50), token(viewer));
        int smallStatements = statements();
        GraphQlResponse bigPage = graphql(FOLLOWERS, Map.of("id", big.id().toString(), "first", 50), token(viewer));
        int bigStatements = statements();

        assertThat(smallPage.<List<Object>>path("$.data.followers.edges")).hasSize(2);
        assertThat(bigPage.<List<Object>>path("$.data.followers.edges")).hasSize(24);
        assertThat(bigPage.<List<Object>>path("$.data.followers.edges[*].node.socialLinks[*]")).hasSize(24 + 12);
        assertThat(bigStatements).as("no per-user statement for the links").isEqualTo(smallStatements);
        assertThat(bigStatements).as("the counter is live").isBetween(1, 25);
    }

    @Test
    void hiddenUsersKeepEmptyLinksInABatchedPage_BR12_7() {
        TestUser owner = createSignedInUser();
        TestUser publicFollower = createSignedInUser();
        TestUser privateFollower = privateUser();
        arrangeFollow(publicFollower, owner);
        arrangeFollow(privateFollower, owner);
        link(publicFollower, "WEBSITE", "https://example.com/p");
        link(privateFollower, "WEBSITE", "https://example.com/q");
        TestUser stranger = createSignedInUser();

        GraphQlResponse response = graphql(FOLLOWERS, Map.of("id", owner.id().toString(), "first", 50), token(stranger));

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        List<Map<String, Object>> nodes = response.path("$.data.followers.edges[*].node");
        assertThat(nodes).hasSize(2);
        for (Map<String, Object> node : nodes) {
            List<?> links = (List<?>) node.get("socialLinks");
            if (node.get("id").equals(publicFollower.id().toString())) {
                assertThat(links).hasSize(1);
            } else {
                assertThat(links).as("a stranger sees no content of a private account").isEmpty();
            }
        }
    }

    @Test
    void theChallengeOfEveryNotificationOfAPageIsReadWithAConstantNumberOfStatements_MINOR6() {
        TestUser small = createSignedInUser();
        TestUser big = createSignedInUser();
        completedChallengeNotifications(small, 2);
        completedChallengeNotifications(big, 20);
        String query = "{ notifications(first: 50) { edges { node { id challenge { id title } } } } }";

        assertThat(graphql(query, token(small)).value("$.errors")).isNull();
        statements();
        GraphQlResponse smallPage = graphql(query, token(small));
        int smallStatements = statements();
        GraphQlResponse bigPage = graphql(query, token(big));
        int bigStatements = statements();

        assertThat(smallPage.<List<Object>>path("$.data.notifications.edges")).hasSize(2);
        assertThat(bigPage.<List<Object>>path("$.data.notifications.edges")).hasSize(20);
        assertThat(bigPage.<List<String>>path("$.data.notifications.edges[*].node.challenge.id")).hasSize(20)
                .doesNotContainNull();
        assertThat(bigStatements).as("no per-notification statement for the challenge").isEqualTo(smallStatements);
        assertThat(bigStatements).as("the counter is live").isBetween(1, 25);
    }

    private void completedChallengeNotifications(TestUser user, int count) {
        UUID template = jdbc.queryForObject("SELECT id FROM challenge_template ORDER BY code LIMIT 1", UUID.class);
        for (int i = 0; i < count; i++) {
            UUID challenge = UUID.randomUUID();
            Timestamp start = Timestamp.from(clock.instant().minusSeconds(86400L * 30));
            Timestamp end = Timestamp.from(clock.instant().plusSeconds(86400L * 30));
            jdbc.update("""
                    INSERT INTO challenge (id, template_id, period_key, title_tr, title_en, rule_type, target, rule_params,
                                           reward_points, starts_at, ends_at)
                    VALUES (?, ?, NULL, ?, ?, 'TOTAL_CHECKINS', 1, '{}'::jsonb, 5, ?, ?)""",
                    challenge, template, "Meydan " + i, "Challenge " + i, start, end);
            Timestamp completed = Timestamp.from(clock.instant().minusSeconds(60));
            jdbc.update("""
                    INSERT INTO user_challenge (user_id, challenge_id, progress, target, status, completed_at, created_at,
                                                updated_at)
                    VALUES (?, ?, 1, 1, 'COMPLETED', ?, ?, ?)""", user.id(), challenge, completed, completed, completed);
            jdbc.update("""
                    INSERT INTO notification (id, recipient_id, type, challenge_id, created_at)
                    VALUES (?, ?, 'CHALLENGE_COMPLETED', ?, ?)""", UUID.randomUUID(), user.id(), challenge,
                    Timestamp.from(clock.instant().minusSeconds(10L * (count - i))));
        }
    }
}
