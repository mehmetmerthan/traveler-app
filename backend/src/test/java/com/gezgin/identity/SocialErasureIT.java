package com.gezgin.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.gezgin.social.SocialGraph;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** BR-16.11, DATA_MODEL section 9, D-049: deleting an account removes its social rows and corrects the counters of others. */
class SocialErasureIT extends IdentityTestBase {

    private void follow(Session who, UUID target) {
        GraphQlResponse response = graphql("mutation($input: FollowInput!) { follow(input: $input) { user { id } } }",
                Map.of("input", Map.of("userId", target.toString())), who.accessToken());
        assertThat(response.value("$.errors")).as(response.body()).isNull();
    }

    private int counter(UUID user, String column) {
        return count("SELECT " + column + " FROM user_stats WHERE user_id = ?", user);
    }

    @Test
    void deletingAnAccountRemovesItsFollowsRequestsAndBlocksAndCorrectsOtherUsersCounters_BR16_11() {
        Session leaving = registerVerified("leaving.social", "leaving.social@example.com");
        Session a = registerVerified("friend.a", "friend.a@example.com");
        Session b = registerVerified("private.b", "private.b@example.com");
        Session c = registerVerified("follower.c", "follower.c@example.com");
        Session d = registerVerified("blocker.d", "blocker.d@example.com");
        Session stays = registerVerified("stays.e", "stays.e@example.com");
        jdbc.update("UPDATE user_profile SET is_private = true WHERE user_id = ?", b.userId());
        follow(leaving, a.userId());
        follow(leaving, b.userId());          // a request
        follow(c, leaving.userId());
        follow(a, leaving.userId());
        follow(stays, a.userId());            // an unrelated follow that must survive
        jdbc.update("INSERT INTO user_block (blocker_id, blocked_id, created_at) VALUES (?, ?, now())",
                d.userId(), leaving.userId());
        jdbc.update("INSERT INTO user_block (blocker_id, blocked_id, created_at) VALUES (?, ?, now())",
                leaving.userId(), stays.userId());
        assertThat(counter(a.userId(), "follower_count")).isEqualTo(2);
        assertThat(counter(a.userId(), "following_count")).isEqualTo(1);
        assertThat(counter(c.userId(), "following_count")).isEqualTo(1);

        GraphQlResponse response = deleteAccount(PASSWORD, leaving.accessToken());

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        for (String table : List.of("user_follow", "follow_request", "user_block")) {
            assertThat(count("SELECT count(*) FROM " + table + " WHERE (" + column(table, 0) + " = ? OR " + column(table, 1)
                    + " = ?)", leaving.userId(), leaving.userId())).as(table).isZero();
        }
        assertThat(counter(a.userId(), "follower_count")).as("a lost a follower").isEqualTo(1);
        assertThat(counter(a.userId(), "following_count")).as("a no longer follows the user").isZero();
        assertThat(counter(c.userId(), "following_count")).isZero();
        assertThat(counter(stays.userId(), "following_count")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM user_follow")).isEqualTo(1);
        List<Map<String, Object>> wrong = jdbc.queryForList("""
                SELECT s.user_id FROM user_stats s
                WHERE s.follower_count <> (SELECT count(*) FROM user_follow f WHERE f.followee_id = s.user_id)
                   OR s.following_count <> (SELECT count(*) FROM user_follow f WHERE f.follower_id = s.user_id)""");
        assertThat(wrong).isEmpty();
        // The block that d held on the user is gone with the account, and nobody can look the user up any more.
        assertThat(count("SELECT count(*) FROM user_block")).isZero();
        assertThat(graphql("query($id: ID!) { user(id: $id) { id } }", Map.of("id", leaving.userId().toString()),
                a.accessToken()).errorCode()).isEqualTo("NOT_FOUND");
    }

    private static String column(String table, int index) {
        return switch (table) {
            case "user_follow" -> index == 0 ? "follower_id" : "followee_id";
            case "follow_request" -> index == 0 ? "requester_id" : "target_id";
            default -> index == 0 ? "blocker_id" : "blocked_id";
        };
    }

    @Autowired
    SocialGraph graph;

    @Autowired
    TransactionTemplate transaction;

    @Test
    void aWrongPasswordNeverQueuesForTheDeletionLock_BR16_11() throws Exception {
        Session leaving = registerVerified("lock.leaving", "lock.leaving@example.com");
        Session other = registerVerified("lock.other", "lock.other@example.com");
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        // Another deletion holds the lock for as long as the test wants.
        CompletableFuture<Void> holder = CompletableFuture.runAsync(() -> transaction.executeWithoutResult(status -> {
            graph.beforeErase();
            locked.countDown();
            try {
                release.await(60, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }));
        try {
            assertThat(locked.await(30, TimeUnit.SECONDS)).isTrue();

            GraphQlResponse wrong = CompletableFuture.supplyAsync(() -> deleteAccount("Wrong-Passw0rd", leaving.accessToken()))
                    .get(30, TimeUnit.SECONDS);

            assertThat(wrong.errorCode()).isEqualTo("INVALID_CREDENTIALS");
            assertThat(count("SELECT count(*) FROM user_account WHERE id = ?", leaving.userId())).isEqualTo(1);
            // A correct deletion waits for the lock and completes once it is released.
            CompletableFuture<GraphQlResponse> right = CompletableFuture
                    .supplyAsync(() -> deleteAccount(PASSWORD, other.accessToken()));
            release.countDown();
            holder.get(30, TimeUnit.SECONDS);
            assertThat(right.get(60, TimeUnit.SECONDS).value("$.errors")).isNull();
            assertThat(count("SELECT count(*) FROM user_account WHERE id = ?", other.userId())).isZero();
        } finally {
            release.countDown();
        }
    }
}
