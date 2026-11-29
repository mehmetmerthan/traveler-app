package com.gezgin.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gezgin.common.i18n.Language;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class GezginPropertiesTest {

    @Test
    void defaultsMatchTheBusinessRules() {
        // One unrelated property makes the binder create the record so every @DefaultValue applies.
        GezginProperties properties = new Binder(
                        new MapConfigurationPropertySource(Map.of("gezgin.token.issuer", "gezgin")))
                .bindOrCreate("gezgin", GezginProperties.class);
        assertThat(properties.timezone()).isEqualTo(ZoneId.of("Europe/Istanbul")); // BR-1.1
        assertThat(properties.supportedLanguages()).containsExactly(Language.TR, Language.EN);
        assertThat(properties.defaultLanguage()).isEqualTo(Language.TR);
        assertThat(properties.graphql().maxDepth()).isEqualTo(15);
        assertThat(properties.graphql().maxComplexity()).isEqualTo(500);
        assertThat(properties.graphql().maxRootFields()).isEqualTo(10);
        assertThat(properties.token().secret()).isEmpty();
    }

    @Test
    void defaultLanguageMustBeSupported() {
        assertThatThrownBy(() -> new GezginProperties(
                ZoneId.of("UTC"), "1.0.0", List.of(Language.EN), Language.TR,
                new GezginProperties.GraphQl(15, 500, 10), new GezginProperties.Token("", "gezgin")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
