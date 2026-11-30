package com.gezgin.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** What the production profile refuses to start with (P6-05). */
class ProductionGuardTest {

    private static MockEnvironment complete() {
        return new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:postgresql://db:5432/gezgin")
                .withProperty("spring.datasource.username", "gezgin")
                .withProperty("spring.datasource.password", "placeholder-password")
                .withProperty("gezgin.token.secret", "0123456789abcdef0123456789abcdef")
                .withProperty("spring.mail.host", "smtp.example.test")
                .withProperty("gezgin.mail.from", "no-reply@example.test")
                .withProperty("gezgin.media.public-base-url", "https://api.example.test");
    }

    private static List<String> problems(MockEnvironment env) {
        return ProductionGuard.problems(env);
    }

    @Test
    void aCompleteConfigurationHasNoProblems() {
        assertThat(problems(complete())).isEmpty();
    }

    @Test
    void everythingMissingIsListedAtOnceByVariableName() {
        assertThat(problems(new MockEnvironment())).containsExactly(
                "SPRING_DATASOURCE_URL is not set", "SPRING_DATASOURCE_USERNAME is not set",
                "SPRING_DATASOURCE_PASSWORD is not set", "GEZGIN_TOKEN_SECRET is not set", "SPRING_MAIL_HOST is not set",
                "GEZGIN_MAIL_FROM is not set", "GEZGIN_MEDIA_PUBLIC_BASE_URL is not set");
    }

    @Test
    void aShortOrPublishedTokenKeyIsRefused() {
        assertThat(problems(complete().withProperty("gezgin.token.secret", "too-short")))
                .containsExactly("GEZGIN_TOKEN_SECRET is shorter than 32 bytes");
        assertThat(problems(complete().withProperty("gezgin.token.secret", DevNetworkGuard.PUBLISHED_TOKEN_SECRET)))
                .containsExactly("GEZGIN_TOKEN_SECRET is the published development key");
    }

    @Test
    void theDevelopmentAdministratorPasswordIsRefused() {
        assertThat(problems(complete().withProperty("gezgin.auth.admin.password", DevNetworkGuard.PUBLISHED_ADMIN_PASSWORD)))
                .containsExactly("GEZGIN_AUTH_ADMIN_PASSWORD is the published development password");
    }

    @Test
    void theDevAndTestProfilesCannotRunInProduction() {
        MockEnvironment dev = complete();
        dev.setActiveProfiles("prod", "dev");
        assertThat(problems(dev)).hasSize(1).first().asString().contains("dev or test profile");
        MockEnvironment test = complete();
        test.setActiveProfiles("prod", "test");
        assertThat(problems(test)).hasSize(1);
    }

    @Test
    void anEnabledAdapterNeedsItsOwnSettings() {
        assertThat(problems(complete().withProperty("gezgin.media.storage.type", "gcs")))
                .containsExactly("GEZGIN_MEDIA_STORAGE_GCS_BUCKET is not set");
        assertThat(problems(complete().withProperty("gezgin.places.provider", "google")))
                .containsExactly("GEZGIN_PLACES_GOOGLE_API_KEY is not set");
        assertThat(problems(complete().withProperty("gezgin.media.storage.type", "s3")))
                .containsExactly("GEZGIN_MEDIA_STORAGE_TYPE must be local or gcs");
        assertThat(problems(complete().withProperty("gezgin.mail.transport", "memory")))
                .containsExactly("GEZGIN_MAIL_TRANSPORT must be smtp (or unset)");
    }

    @Test
    void graphiqlAndIntrospectionMustBeOff() {
        assertThat(problems(complete().withProperty("spring.graphql.graphiql.enabled", "true"))).hasSize(1);
        assertThat(problems(complete().withProperty("spring.graphql.schema.introspection.enabled", "true"))).hasSize(1);
    }

    @Test
    void noMessageCarriesAValue() {
        MockEnvironment env = complete().withProperty("gezgin.token.secret", "short-secret-value")
                .withProperty("spring.datasource.password", "");

        assertThat(String.join(" ", problems(env))).doesNotContain("short-secret-value").doesNotContain("placeholder");
    }

    @Test
    void theEarlyCheckStopsOnlyAProdStartAndNamesEveryProblem() {
        MockEnvironment prod = new MockEnvironment();
        prod.setActiveProfiles("prod");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ProductionEnvironmentCheck.check(prod))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SPRING_DATASOURCE_URL is not set")
                .hasMessageContaining("GEZGIN_TOKEN_SECRET is not set")
                .hasMessageContaining("SPRING_MAIL_HOST is not set");
        ProductionEnvironmentCheck.check(new MockEnvironment());
        MockEnvironment dev = new MockEnvironment();
        dev.setActiveProfiles("dev");
        ProductionEnvironmentCheck.check(dev);
        MockEnvironment complete = complete();
        complete.setActiveProfiles("prod");
        ProductionEnvironmentCheck.check(complete);
    }
}
