package com.gezgin.common.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** P6-02 MINOR-4: a blank signing key stops startup outside the dev and test profiles. */
class TokenSecretStartupTest {

    private static MockEnvironment profile(String... profiles) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profiles);
        return environment;
    }

    @Test
    void aBlankSecretFailsStartupOutsideDevAndTest() {
        assertThatThrownBy(() -> SecurityConfig.requireSigningKey("", profile()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("GEZGIN_TOKEN_SECRET");
        assertThatThrownBy(() -> SecurityConfig.requireSigningKey("   ", profile("prod")))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> SecurityConfig.requireSigningKey(null, profile("probe")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void devAndTestMayStartWithoutOne() {
        assertThatCode(() -> SecurityConfig.requireSigningKey("", profile("dev"))).doesNotThrowAnyException();
        assertThatCode(() -> SecurityConfig.requireSigningKey("", profile("test"))).doesNotThrowAnyException();
    }

    @Test
    void aConfiguredSecretStartsInAnyProfile() {
        assertThatCode(() -> SecurityConfig.requireSigningKey("a-signing-key-of-at-least-32-bytes!!", profile("prod")))
                .doesNotThrowAnyException();
    }
}
