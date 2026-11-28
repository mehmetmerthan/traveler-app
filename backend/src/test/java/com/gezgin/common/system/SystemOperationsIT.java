package com.gezgin.common.system;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.IntegrationTestBase;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SystemOperationsIT extends IntegrationTestBase {

    private static final String APP_INFO = """
            { appInfo { serverVersion minimumSupportedAppVersion supportedLanguages defaultLanguage serverTime } }
            """;

    @Test
    void pingAnswersPongOverHttpWithoutAToken() {
        GraphQlResponse response = graphql("{ ping }");

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.<String>path("$.data.ping")).isEqualTo("pong");
        assertThat(response.value("$.errors")).isNull();
    }

    @Test
    void appInfoIsPublicAndReportsServerTimeFromTheInjectedClock() {
        GraphQlResponse first = graphql(APP_INFO);
        assertThat(first.status()).isEqualTo(200);
        assertThat(first.<String>path("$.data.appInfo.serverTime")).isEqualTo("2026-01-15T10:00:00.000Z");

        clock.advance(Duration.ofHours(5).plusMillis(250));
        GraphQlResponse second = graphql(APP_INFO);
        assertThat(second.<String>path("$.data.appInfo.serverTime")).isEqualTo("2026-01-15T15:00:00.250Z");
    }

    @Test
    void appInfoListsLanguagesTurkishFirstAndMinimumVersion() {
        GraphQlResponse response = graphql(APP_INFO);

        assertThat(response.<List<String>>path("$.data.appInfo.supportedLanguages")).containsExactly("TR", "EN");
        assertThat(response.<String>path("$.data.appInfo.defaultLanguage")).isEqualTo("TR");
        assertThat(response.<String>path("$.data.appInfo.minimumSupportedAppVersion")).isEqualTo("1.0.0");
        assertThat(response.<String>path("$.data.appInfo.serverVersion")).isNotBlank();
    }

    @Test
    void publicOperationsWorkWithAValidAndWithAnInvalidToken() {
        String valid = accessToken(UUID.randomUUID());

        assertThat(graphql("{ ping }", valid).<String>path("$.data.ping")).isEqualTo("pong");
        assertThat(graphql("{ ping }", "garbage").<String>path("$.data.ping")).isEqualTo("pong");
        assertThat(graphql(APP_INFO, "garbage").<String>path("$.data.appInfo.defaultLanguage")).isEqualTo("TR");
    }

    @Test
    void healthEndpointAnswersUpWithoutDetails() {
        GraphQlResponse health = get("/actuator/health");

        assertThat(health.status()).isEqualTo(200);
        assertThat(health.<String>path("$.status")).isEqualTo("UP");
        assertThat(health.body()).doesNotContain("components").doesNotContain("postgres").doesNotContain("jdbc");
    }

    @Test
    void flywayBaselineCreatedAppConfigAndHibernateValidatedIt() {
        Integer applied = jdbc.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE version = '1' AND success", Integer.class);
        assertThat(applied).isEqualTo(1);
        Integer columns = jdbc.queryForObject(
                "SELECT count(*) FROM information_schema.columns WHERE table_name = 'app_config'", Integer.class);
        assertThat(columns).isEqualTo(4);
    }
}
