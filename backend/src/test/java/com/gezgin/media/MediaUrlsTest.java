package com.gezgin.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** The media URL origin: configured, trimmed, and required outside dev and test. */
class MediaUrlsTest {

    private static MediaProperties properties(String baseUrl) {
        return new MediaProperties(MediaProperties.Storage.local("x"),
                new MediaProperties.Image(1600, 320, 0.85, 0.8, 16_000_000, 2, Duration.ofSeconds(1)),
                new MediaProperties.Upload(0, 1, 1), new MediaProperties.Cleanup(Duration.ofHours(24), Duration.ofHours(1)),
                baseUrl);
    }

    private static MockEnvironment profile(String... profiles) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profiles);
        return environment;
    }

    @Test
    void theConfiguredBaseUrlIsUsedAndTrailingSlashesAreTrimmed() {
        assertThat(new MediaUrls(properties("https://api.example.com"), profile()).file("KEY"))
                .isEqualTo("https://api.example.com/api/media/files/KEY");
        assertThat(new MediaUrls(properties(" https://api.example.com/// "), profile()).file("KEY"))
                .isEqualTo("https://api.example.com/api/media/files/KEY");
        assertThat(new MediaUrls(properties("http://10.0.2.2:8080/"), profile("dev")).file("K"))
                .isEqualTo("http://10.0.2.2:8080/api/media/files/K");
    }

    @Test
    void outsideDevAndTestABaseUrlIsRequiredAndStartupFailsClearly() {
        assertThatThrownBy(() -> new MediaUrls(properties(""), profile()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("GEZGIN_MEDIA_PUBLIC_BASE_URL");
        assertThatThrownBy(() -> new MediaUrls(properties("  "), profile("prod")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("public-base-url");
    }

    @Test
    void devAndTestMayLeaveItBlankAndDeriveTheOriginFromTheRequest() {
        assertThat(new MediaUrls(properties(""), profile("dev")).file("KEY")).isEqualTo("/api/media/files/KEY");
        assertThat(new MediaUrls(properties(""), profile("test")).file("KEY")).isEqualTo("/api/media/files/KEY");
    }

    @Test
    void aBaseUrlThatIsNotAbsoluteHttpIsRejected() {
        for (String bad : new String[] {"api.example.com", "ftp://example.com", "/relative", "https://"}) {
            assertThatThrownBy(() -> new MediaUrls(properties(bad), profile("dev"))).as(bad)
                    .isInstanceOf(IllegalStateException.class);
        }
    }
}
