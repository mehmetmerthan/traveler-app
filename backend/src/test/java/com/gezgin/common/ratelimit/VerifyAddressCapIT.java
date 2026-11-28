package com.gezgin.common.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.IntegrationTestBase;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** BR-16.12: code verification is capped per client address before any per-email key is created. */
class VerifyAddressCapIT extends IntegrationTestBase {

    private GraphQlResponse verify(String email) {
        return graphql("mutation($i: VerifyEmailInput!) { verifyEmail(input: $i) { accessToken } }",
                Map.of("i", Map.of("email", email, "code", "123456")), null);
    }

    @Test
    void oneAddressCreatesAtMostItsCapOfPerEmailKeys() {
        for (int i = 0; i < 60; i++) {
            assertThat(verify("user" + i + "@example.com").errorCode()).as("attempt %d", i).isEqualTo("INVALID_CODE");
        }

        GraphQlResponse blocked = verify("user60@example.com");

        assertThat(blocked.errorCode()).isEqualTo("RATE_LIMITED");
        // One key for the address plus one per email attempted; the blocked attempt created none.
        assertThat(rateLimiter.size("verify")).isEqualTo(61);

        clock.advance(Duration.ofMinutes(16));
        assertThat(verify("user61@example.com").errorCode()).isEqualTo("INVALID_CODE");
    }
}
