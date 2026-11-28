package com.gezgin.common.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.IntegrationTestBase;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** BR-16.12, D-022: bounded, partitioned limiter state cannot be used to lock other users out. */
@TestPropertySource(properties = "gezgin.rate-limit.max-keys-per-family=5")
class RateLimiterFamiliesIT extends IntegrationTestBase {

    private GraphQlResponse verify(String email) {
        return graphql("mutation($i: VerifyEmailInput!) { verifyEmail(input: $i) { accessToken } }",
                Map.of("i", Map.of("email", email, "code", "123456")), null);
    }

    private GraphQlResponse login(String login) {
        return graphql("mutation($i: LoginInput!) { login(input: $i) { accessToken } }",
                Map.of("i", Map.of("login", login, "password", "Passw0rd!x")), null);
    }

    private GraphQlResponse register(String name) {
        return graphql("mutation($i: RegisterInput!) { register(input: $i) { email } }",
                Map.of("i", Map.of("firstName", "A", "lastName", "B", "username", name, "email", name + "@example.com",
                        "password", "Passw0rd!x", "passwordConfirmation", "Passw0rd!x")), null);
    }

    @Test
    void aFullVerifyFamilyDoesNotAffectSignInRegistrationOrResetOfOtherUsers() {
        for (int i = 0; i < 5; i++) {
            rateLimiter.hit("verify:junk" + i, 10, Duration.ofMinutes(15));
        }

        assertThat(verify("attacker-target@example.com").errorCode()).isEqualTo("RATE_LIMITED");
        assertThat(login("someone.else").errorCode()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(register("fresh.user").value("$.errors")).isNull();
        assertThat(graphql("mutation { requestPasswordReset(input: { email: \"fresh.user@example.com\" }) { email } }")
                .value("$.errors")).isNull();
    }

}
