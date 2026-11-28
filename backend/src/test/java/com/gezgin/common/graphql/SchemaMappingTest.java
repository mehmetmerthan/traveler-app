package com.gezgin.common.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.SharedPostgres;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.autoconfigure.GraphQlSourceBuilderCustomizer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.graphql.execution.SchemaReport;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * The context starts with only the real contract (no probe schema) and every schema field has a
 * resolver: the schema inspection report lists no unmapped field.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Import(SchemaMappingTest.Capture.class)
class SchemaMappingTest {

    static final AtomicReference<SchemaReport> REPORT = new AtomicReference<>();

    @TestConfiguration(proxyBeanMethods = false)
    static class Capture {

        @Bean
        GraphQlSourceBuilderCustomizer schemaReportCapture() {
            return builder -> builder.inspectSchemaMappings(REPORT::set);
        }
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        SharedPostgres.register(registry);
        com.gezgin.support.TestMediaDirectory.register(registry);
    }

    @Autowired
    org.springframework.graphql.execution.GraphQlSource graphQlSource;

    @Test
    void contextStartsAndEverySchemaFieldIsMapped() {
        SchemaReport report = REPORT.get();

        assertThat(graphQlSource.schema().getQueryType().getFieldDefinition("ping")).isNotNull();
        assertThat(report).as("schema inspection ran").isNotNull();
        assertThat(report.unmappedFields()).isEmpty();
        assertThat(report.unmappedArguments()).isEmpty();
        assertThat(report.fieldNullnessErrors()).isEmpty();
        assertThat(report.unmappedRegistrations()).isEmpty();
    }

    @Test
    void realContractContainsNoTestOnlyFields() {
        assertThat(graphQlSource.schema().getQueryType().getFieldDefinitions())
                .extracting(f -> f.getName())
                .containsExactlyInAnyOrder(
                        "ping",
                        "appInfo",
                        "me",
                        "user",
                        "provinces",
                        "notificationPreferences",
                        "staticPage");
        assertThat(graphQlSource.schema().getMutationType().getFieldDefinitions())
                .extracting(f -> f.getName())
                .containsExactlyInAnyOrder(
                        "register",
                        "verifyEmail",
                        "resendVerificationCode",
                        "login",
                        "refreshSession",
                        "logout",
                        "requestPasswordReset",
                        "resetPassword",
                        "changePassword",
                        "deleteAccount",
                        "updateProfile",
                        "setProfilePrivacy",
                        "setHometown",
                        "setSocialLinks",
                        "setLanguage",
                        "updateNotificationPreference",
                        "sendFeedback");
    }
}
