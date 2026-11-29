package com.gezgin.common.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** P6-02 MINOR-7: the published development credentials never meet a network-facing bind address. */
class DevNetworkGuardTest {

    private static final String OWN_SECRET = "my-own-long-signing-key-for-the-lan-0123456789";
    private static final String OWN_PASSWORD = "My-Own-Admin-Pass-9";

    @Test
    void loopbackIsAlwaysAllowedWithThePublishedValues() {
        for (String address : new String[] {"127.0.0.1", "localhost", "::1", " 127.0.0.1 "}) {
            assertThatCode(() -> DevNetworkGuard.check(address, DevNetworkGuard.PUBLISHED_TOKEN_SECRET,
                    DevNetworkGuard.PUBLISHED_ADMIN_PASSWORD)).as(address).doesNotThrowAnyException();
        }
    }

    @Test
    void aLanAddressIsRefusedWhileEitherPublishedValueIsInUse() {
        for (String address : new String[] {"0.0.0.0", "192.168.1.20", "::", ""}) {
            assertThatThrownBy(() -> DevNetworkGuard.check(address, DevNetworkGuard.PUBLISHED_TOKEN_SECRET, OWN_PASSWORD))
                    .as("published secret on " + address).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("GEZGIN_TOKEN_SECRET");
            assertThatThrownBy(() -> DevNetworkGuard.check(address, OWN_SECRET, DevNetworkGuard.PUBLISHED_ADMIN_PASSWORD))
                    .as("published password on " + address).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("GEZGIN_AUTH_ADMIN_PASSWORD");
        }
    }

    @Test
    void aLanAddressIsAllowedOnceBothValuesAreOverridden() {
        assertThatCode(() -> DevNetworkGuard.check("0.0.0.0", OWN_SECRET, OWN_PASSWORD)).doesNotThrowAnyException();
    }

    @Test
    void theConstantsEqualTheValuesOfApplicationDevYml() throws Exception {
        org.springframework.boot.env.YamlPropertySourceLoader loader = new org.springframework.boot.env.YamlPropertySourceLoader();
        var sources = loader.load("dev", new org.springframework.core.io.ClassPathResource("application-dev.yml"));
        org.assertj.core.api.Assertions.assertThat(sources.get(0).getProperty("gezgin.token.secret"))
                .isEqualTo(DevNetworkGuard.PUBLISHED_TOKEN_SECRET);
        org.assertj.core.api.Assertions.assertThat(sources.get(0).getProperty("gezgin.auth.admin.password"))
                .isEqualTo(DevNetworkGuard.PUBLISHED_ADMIN_PASSWORD);
    }
}
