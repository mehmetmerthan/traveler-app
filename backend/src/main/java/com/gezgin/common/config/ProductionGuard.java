package com.gezgin.common.config;

import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Fails the start of a {@code prod} deployment (first as {@link ProductionEnvironmentCheck}, before any bean exists; this bean repeats
 * the check as a safety net and logs the optional features) that is missing something production needs or that carries a development value
 * (P6-05, docs/ops/DEPLOYMENT.md). Nothing defaults to a dev value in {@code application-prod.yml}, so a variable that was
 * forgotten shows up here as one message that lists every problem. Messages name the environment variable, never a value.
 *
 * <p>Checked: the {@code dev} and {@code test} profiles are not active, the database connection, a token signing key of at
 * least 32 bytes that is not one of the published development keys, an SMTP host and sender address, the public base URL of
 * the media files, a bucket when the bucket adapter is on, a key when Google Places is on, and that the published development
 * administrator password is not in use. Optional features that are off (Google Places, Expo push, the bucket) only log a line.
 */
@Component
@Profile("prod")
public class ProductionGuard {

    private static final Logger LOG = LoggerFactory.getLogger(ProductionGuard.class);
    private static final int MIN_SECRET_BYTES = 32;

    ProductionGuard(Environment environment) {
        for (String note : notes(environment)) {
            LOG.info("Production configuration: {}", note);
        }
        List<String> problems = problems(environment);
        if (!problems.isEmpty()) {
            throw new IllegalStateException("The production configuration is incomplete or unsafe (docs/ops/DEPLOYMENT.md):\n - "
                    + String.join("\n - ", problems));
        }
    }

    /** Every reason the configuration cannot be used in production; empty when it can. */
    static List<String> problems(Environment env) {
        List<String> problems = new ArrayList<>();
        if (env.acceptsProfiles(Profiles.of("dev", "test"))) {
            problems.add("the dev or test profile is active together with prod: set SPRING_PROFILES_ACTIVE=prod and nothing else");
        }
        require(env, problems, "spring.datasource.url", "SPRING_DATASOURCE_URL");
        require(env, problems, "spring.datasource.username", "SPRING_DATASOURCE_USERNAME");
        require(env, problems, "spring.datasource.password", "SPRING_DATASOURCE_PASSWORD");

        String secret = value(env, "gezgin.token.secret");
        if (secret.isBlank()) {
            problems.add("GEZGIN_TOKEN_SECRET is not set");
        } else if (secret.getBytes(java.nio.charset.StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            problems.add("GEZGIN_TOKEN_SECRET is shorter than 32 bytes");
        } else if (secret.equals(DevNetworkGuard.PUBLISHED_TOKEN_SECRET)) {
            problems.add("GEZGIN_TOKEN_SECRET is the published development key");
        }
        if (DevNetworkGuard.PUBLISHED_ADMIN_PASSWORD.equals(value(env, "gezgin.auth.admin.password"))) {
            problems.add("GEZGIN_AUTH_ADMIN_PASSWORD is the published development password");
        }

        if (!"smtp".equalsIgnoreCase(env.getProperty("gezgin.mail.transport", "smtp").strip())) {
            problems.add("GEZGIN_MAIL_TRANSPORT must be smtp (or unset)");
        }
        require(env, problems, "spring.mail.host", "SPRING_MAIL_HOST");
        require(env, problems, "gezgin.mail.from", "GEZGIN_MAIL_FROM");
        require(env, problems, "gezgin.media.public-base-url", "GEZGIN_MEDIA_PUBLIC_BASE_URL");

        String storage = env.getProperty("gezgin.media.storage.type", "local").strip().toLowerCase(java.util.Locale.ROOT);
        if (storage.equals("gcs")) {
            require(env, problems, "gezgin.media.storage.gcs.bucket", "GEZGIN_MEDIA_STORAGE_GCS_BUCKET");
        } else if (!storage.equals("local")) {
            problems.add("GEZGIN_MEDIA_STORAGE_TYPE must be local or gcs");
        }
        if ("google".equalsIgnoreCase(env.getProperty("gezgin.places.provider", "database").strip())) {
            require(env, problems, "gezgin.places.google.api-key", "GEZGIN_PLACES_GOOGLE_API_KEY");
        }
        if ("true".equalsIgnoreCase(value(env, "spring.graphql.graphiql.enabled"))
                || "true".equalsIgnoreCase(value(env, "spring.graphql.schema.introspection.enabled"))) {
            problems.add("GraphiQL and schema introspection must stay off in production");
        }
        return problems;
    }

    /** Lines about optional features, for the start-up log. */
    static List<String> notes(Environment env) {
        List<String> notes = new ArrayList<>();
        String storage = env.getProperty("gezgin.media.storage.type", "local").strip();
        notes.add("media storage: " + storage + ("local".equalsIgnoreCase(storage)
                ? " (files live in the container: mount a volume at GEZGIN_MEDIA_STORAGE_DIRECTORY)" : ""));
        notes.add("place provider: " + env.getProperty("gezgin.places.provider", "database"));
        notes.add("push sender: " + env.getProperty("gezgin.push.sender", "log"));
        String base = value(env, "gezgin.media.public-base-url");
        if (!base.isBlank() && !base.startsWith("https://")) {
            notes.add("GEZGIN_MEDIA_PUBLIC_BASE_URL is not https: fine behind a local test, not for the internet");
        }
        return notes;
    }

    private static void require(Environment env, List<String> problems, String property, String variable) {
        if (value(env, property).isBlank()) {
            problems.add(variable + " is not set");
        }
    }

    private static String value(Environment env, String property) {
        String value = env.getProperty(property);
        return value == null ? "" : value.strip();
    }
}
