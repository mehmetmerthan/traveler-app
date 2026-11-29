package com.gezgin.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * BR-16.9 and BR-16.11 for the notification module: signing out removes the push token of the session, and deleting the
 * account removes its notifications (as recipient or actor) and tokens.
 */
class NotificationSessionIT extends IdentityTestBase {

    private static final String TOKEN_A = "ExponentPushToken[session-a-device-0001]";
    private static final String TOKEN_B = "ExponentPushToken[session-b-device-0002]";

    private GraphQlResponse register(String accessToken, String token) {
        return graphql("mutation { registerPushToken(input: { token: \"%s\", platform: IOS }) { success } }".formatted(token),
                accessToken);
    }

    private List<String> tokensOf(UUID user) {
        return jdbc.queryForList("SELECT token FROM push_token WHERE user_id = ? ORDER BY token", String.class, user);
    }

    @Test
    void signingOutRemovesThePushTokenOfThatSessionOnly_BR16_9() {
        Session first = registerVerified("push.one", "push.one@example.com");
        Session second = signInAgain("push.one");
        assertThat(register(first.accessToken(), TOKEN_A).value("$.errors")).isNull();
        assertThat(register(second.accessToken(), TOKEN_B).value("$.errors")).isNull();
        assertThat(tokensOf(first.userId())).containsExactly(TOKEN_A, TOKEN_B);

        GraphQlResponse response = logout(first.refreshToken(), first.accessToken());

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat(tokensOf(first.userId())).containsExactly(TOKEN_B);
    }

    @Test
    void changingThePasswordRemovesTheTokensOfTheOtherSessionsOnly_BR16_10() {
        Session first = registerVerified("push.two", "push.two@example.com");
        Session second = signInAgain("push.two");
        register(first.accessToken(), TOKEN_A);
        register(second.accessToken(), TOKEN_B);

        GraphQlResponse response = changePassword(PASSWORD, "Another-Pass-9", second.accessToken());

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat(tokensOf(first.userId())).containsExactly(TOKEN_B);
    }

    @Test
    void aReusedRefreshTokenEndsTheSessionAndItsPushToken_BR16_8() {
        Session session = registerVerified("push.three", "push.three@example.com");
        register(session.accessToken(), TOKEN_A);
        GraphQlResponse rotated = refresh(session.refreshToken());
        assertThat(rotated.value("$.errors")).as(rotated.body()).isNull();

        // The old refresh token again: reuse revokes the family.
        refresh(session.refreshToken());

        assertThat(tokensOf(session.userId())).isEmpty();
    }

    @Test
    void aTokenSurvivesTheRotationOfItsSession() {
        Session session = registerVerified("push.four", "push.four@example.com");
        register(session.accessToken(), TOKEN_A);

        GraphQlResponse rotated = refresh(session.refreshToken());

        assertThat(rotated.value("$.errors")).as(rotated.body()).isNull();
        assertThat(tokensOf(session.userId())).containsExactly(TOKEN_A);
    }

    @Test
    void deletingAnAccountRemovesItsNotificationsAsRecipientAndAsActorAndItsTokens_BR16_11() {
        Session leaving = registerVerified("leaver.push", "leaver.push@example.com");
        Session friend = registerVerified("friend.push", "friend.push@example.com");
        graphql("mutation { follow(input: { userId: \"%s\" }) { user { id } } }".formatted(leaving.userId()),
                friend.accessToken());
        clock.advance(Duration.ofSeconds(1));
        graphql("mutation { follow(input: { userId: \"%s\" }) { user { id } } }".formatted(friend.userId()),
                leaving.accessToken());
        register(leaving.accessToken(), TOKEN_A);
        register(friend.accessToken(), TOKEN_B);
        assertThat(count("SELECT count(*) FROM notification")).isEqualTo(2);

        GraphQlResponse response = deleteAccount(PASSWORD, leaving.accessToken());

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat(count("SELECT count(*) FROM notification")).as("received and caused notifications").isZero();
        assertThat(tokensOf(leaving.userId())).isEmpty();
        assertThat(tokensOf(friend.userId())).containsExactly(TOKEN_B);
    }
}
